package dev.busato.lupus.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import tools.jackson.databind.JsonNode;
import dev.busato.lupus.model.Game;
import dev.busato.lupus.model.GamePlayer;
import dev.busato.lupus.model.Role;
import dev.busato.lupus.repository.GamePlayerRepository;
import dev.busato.lupus.repository.GameRepository;
import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.WebSocketHttpHeaders;
import tools.jackson.databind.ObjectMapper;

/**
 * The live room over a real server and real WebSocket clients (rules: docs/expected-behavior.md, section 9):
 * update after a committed POST, the master's vote draft echoed to the room, the draft for a late joiner, the
 * MASTER_FREE votes, the pack's draft between living wolves, and the close of an unknown game. No rollback here: every user has a random suffix.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class GameSocketFlowTest {

  private static final String PASSWORD = "Passw0rd!";
  private static final int NOT_ACCEPTABLE = 1003;

  @LocalServerPort private int port;
  @Autowired private GameRepository gameRepository;
  @Autowired private GamePlayerRepository gamePlayerRepository;
  @Autowired private PlatformTransactionManager transactions;
  @Autowired private ObjectMapper mapper;

  private final StandardWebSocketClient ws = new StandardWebSocketClient();
  private final Map<String, Account> accounts = new HashMap<>();

  /** A logged-in user: its HTTP client keeps the cookies (JSESSIONID, XSRF-TOKEN) in its own jar. */
  private record Account(RestClient http, CookieManager jar) {}

  /** The status and the Location header of a POST. */
  private record Reply(int status, String location) {}

  /** A WebSocket client that queues what the server sends and how it closes. */
  private static final class Client extends TextWebSocketHandler {
    final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
    final BlockingQueue<CloseStatus> closes = new LinkedBlockingQueue<>();
    WebSocketSession session;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
      this.session = session;
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
      messages.add(message.getPayload());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
      closes.add(status);
    }

    void send(String json) throws IOException {
      session.sendMessage(new TextMessage(json));
    }
  }

  // ---- HTTP helpers ----

  /** Signs up a new user; the signup logs him in (JSESSIONID in his jar). */
  private void signup(String username) throws Exception {
    CookieManager jar = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
    HttpClient httpClient = HttpClient.newBuilder().cookieHandler(jar).build();
    RestClient http = RestClient.builder()
        .baseUrl("http://localhost:" + port)
        .requestFactory(new JdkClientHttpRequestFactory(httpClient))
        .build();
    accounts.put(username, new Account(http, jar));
    // any GET makes the SPA CSRF filter set the XSRF-TOKEN cookie
    http.get().uri("/api/rules/roles").exchange((req, res) -> res.getStatusCode().value());
    Reply reply = post(username, "/signup", "{\"username\": \"%s\", \"email\": \"%s@test.it\", \"password\": \"%s\"}"
        .formatted(username, username, PASSWORD));
    assertThat(reply.status()).isEqualTo(201);
  }

  private Reply post(String user, String path, String json) {
    Account account = accounts.get(user);
    return account.http().post().uri(path)
        .header("X-XSRF-TOKEN", cookie(account.jar(), "XSRF-TOKEN"))
        .contentType(MediaType.APPLICATION_JSON)
        .body(json)
        .exchange((req, res) -> new Reply(res.getStatusCode().value(), res.getHeaders().getFirst(HttpHeaders.LOCATION)));
  }

  private static String cookie(CookieManager jar, String name) {
    return jar.getCookieStore().getCookies().stream()
        .filter(c -> c.getName().equals(name))
        .map(HttpCookie::getValue)
        .findFirst()
        .orElseThrow();
  }

  /** Creates a game as the master (first username) and returns its publicId. */
  private String createGame(String master, List<String> players, String roles, boolean masterFree) throws Exception {
    String names = players.stream().map(p -> "\"" + p + "\"").collect(Collectors.joining(", "));
    String settings = masterFree ? ", \"settings\": [\"MASTER_FREE\"]" : "";
    Reply reply = post(master, "/game/create",
        "{\"players\": [" + names + "], \"roles\": {" + roles + "}" + settings + "}");
    assertThat(reply.status()).isEqualTo(201);
    return reply.location().substring("/village/".length());
  }

  /** Sets the role of each seat by username: the roles are dealt at random, so the test fixes them. */
  private void assignRoles(String publicId, Map<String, Role> byUser) {
    // one transaction, so the seats are managed entities and the change is flushed on commit
    new TransactionTemplate(transactions).executeWithoutResult(status -> {
      Game game = gameRepository.findByPublicId(publicId).orElseThrow();
      for (GamePlayer seat : gamePlayerRepository.findSeats(game)) {
        seat.setRole(byUser.get(seat.getPlayer().getUsername()));
      }
    });
  }

  // ---- WebSocket helpers ----

  /** Connects a WebSocket; a non-null user sends his session cookie in the handshake. */
  private Client connect(String publicId, String user) throws Exception {
    Client client = new Client();
    WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
    headers.setOrigin("http://localhost:" + port);
    if (user != null) {
      headers.add("Cookie", "JSESSIONID=" + cookie(accounts.get(user).jar(), "JSESSIONID"));
    }
    ws.execute(client, headers, URI.create("ws://localhost:" + port + "/gameWS/" + publicId)).get(5, TimeUnit.SECONDS);
    return client;
  }

  /** The next message of the queue, within 5 seconds. */
  private String next(Client client) throws InterruptedException {
    String message = client.messages.poll(5, TimeUnit.SECONDS);
    assertThat(message).as("a message within 5 s").isNotNull();
    return message;
  }

  /** Nothing arrives within 500 ms. */
  private void silence(Client client) throws InterruptedException {
    assertThat(client.messages.poll(500, TimeUnit.MILLISECONDS)).isNull();
  }

  private JsonNode json(String message) {
    return mapper.readTree(message);
  }

  private JsonNode expected(String json) {
    return mapper.readTree(json);
  }

  // ---- game body helpers ----

  private static String act(String actor, String type, String target) {
    return "{\"actor\": \"%s\", \"type\": \"%s\", \"target\": %s}"
        .formatted(actor, type, target == null ? "null" : "\"" + target + "\"");
  }

  private static String actions(String... items) {
    return "{\"actions\": [" + String.join(", ", items) + "]}";
  }

  /** A body with votes given as pairs: voter1, target1, voter2, target2, ... */
  private static String votes(String... pairs) {
    List<String> items = new java.util.ArrayList<>();
    for (int i = 0; i < pairs.length; i += 2) {
      items.add("{\"voter\": \"%s\", \"target\": \"%s\"}".formatted(pairs[i], pairs[i + 1]));
    }
    return "{\"votes\": [" + String.join(", ", items) + "]}";
  }

  /** The day votes of the seats: everybody votes {@code target}, except the overrides (voter1, target1, ...). */
  private static String voteAll(List<String> voters, String target, String... overrides) {
    Map<String, String> except = new HashMap<>();
    for (int i = 0; i < overrides.length; i += 2) except.put(overrides[i], overrides[i + 1]);
    String[] pairs = voters.stream()
        .flatMap(v -> java.util.stream.Stream.of(v, except.getOrDefault(v, target)))
        .toArray(String[]::new);
    return votes(pairs);
  }

  /** Non-MASTER_FREE game: the master creates it with 5 players (seer, wolf, 3 farmers) and the night is played. */
  private record Room(String publicId, String master, String seer, String wolf, String f1, String f2, String f3) {}

  /** Creates a game with fixed roles and plays night 1 (seer looks at wolf, wolf mauls f1): the day vote opens. */
  private Room dayVoteRoom(String tag) throws Exception {
    Room r = new Room(null, tag + "m", tag + "s", tag + "w", tag + "1", tag + "2", tag + "3");
    for (String user : List.of(r.master(), r.seer(), r.wolf(), r.f1(), r.f2(), r.f3())) signup(user);
    String publicId = createGame(r.master(), List.of(r.seer(), r.wolf(), r.f1(), r.f2(), r.f3()),
        "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3", false);
    assignRoles(publicId, Map.of(r.seer(), Role.SEER, r.wolf(), Role.WOLF, r.f1(), Role.FARMER,
        r.f2(), Role.FARMER, r.f3(), Role.FARMER));
    Reply night = post(r.master(), "/game/actions/" + publicId,
        actions(act(r.seer(), "INVESTIGATE", r.wolf()), act(r.wolf(), "MAUL", r.f1())));
    assertThat(night.status()).isEqualTo(200);
    return new Room(publicId, r.master(), r.seer(), r.wolf(), r.f1(), r.f2(), r.f3());
  }

  // ---- tests ----

  /** 1: an anonymous client in the room gets update after the master's committed POST; a refused POST sends nothing. */
  @Test
  void updateAfterACommittedPostOnly() throws Exception {
    String tag = "gsf" + UUID.randomUUID().toString().substring(0, 8);
    String master = tag + "m";
    String seer = tag + "s";
    String wolf = tag + "w";
    String f1 = tag + "1";
    String f2 = tag + "2";
    String f3 = tag + "3";
    for (String user : List.of(master, seer, wolf, f1, f2, f3)) signup(user);
    String publicId = createGame(master, List.of(seer, wolf, f1, f2, f3),
        "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3", false);
    assignRoles(publicId, Map.of(seer, Role.SEER, wolf, Role.WOLF, f1, Role.FARMER, f2, Role.FARMER, f3, Role.FARMER));
    Client anonymous = connect(publicId, null);

    Reply ok = post(master, "/game/actions/" + publicId,
        actions(act(seer, "INVESTIGATE", wolf), act(wolf, "MAUL", f1)));
    assertThat(ok.status()).isEqualTo(200);
    assertThat(json(next(anonymous))).isEqualTo(expected("{\"type\": \"update\"}"));

    // night is over: the same actions are refused (4xx) and nothing is sent
    Reply refused = post(master, "/game/actions/" + publicId,
        actions(act(seer, "INVESTIGATE", wolf), act(wolf, "MAUL", f1)));
    assertThat(refused.status()).isBetween(400, 499);
    silence(anonymous);
  }

  /** 2: the master's draft goes to the whole room; an anonymous draft goes nowhere. */
  @Test
  void masterDraftIsEchoedToTheRoom() throws Exception {
    String tag = "gsf" + UUID.randomUUID().toString().substring(0, 8);
    Room room = dayVoteRoom(tag);
    Client master = connect(room.publicId(), room.master());
    Client anonymous = connect(room.publicId(), null);

    String draft = "{\"type\": \"votes\", \"votes\": {\"%s\": \"%s\", \"%s\": null}}"
        .formatted(room.f2(), room.wolf(), room.seer());
    master.send(draft);
    JsonNode echo = expected("{\"type\": \"votes\", \"votes\": {\"%s\": \"%s\", \"%s\": null}}"
        .formatted(room.f2(), room.wolf(), room.seer()));
    assertThat(json(next(master))).isEqualTo(echo);
    assertThat(json(next(anonymous))).isEqualTo(echo);

    // an anonymous client's draft is ignored by everybody
    anonymous.send(draft);
    silence(master);
    silence(anonymous);
  }

  /** 3: a late joiner gets the current draft; after the subphase changes it gets no votes message. */
  @Test
  void lateJoinerGetsTheDraftOnlyWhileItIsCurrent() throws Exception {
    String tag = "gsf" + UUID.randomUUID().toString().substring(0, 8);
    Room room = dayVoteRoom(tag);
    Client master = connect(room.publicId(), room.master());
    master.send("{\"type\": \"votes\", \"votes\": {\"%s\": \"%s\"}}".formatted(room.f2(), room.wolf()));
    next(master); // the echo

    Client late = connect(room.publicId(), null);
    assertThat(json(next(late))).isEqualTo(expected("{\"type\": \"votes\", \"votes\": {\"%s\": \"%s\"}}"
        .formatted(room.f2(), room.wolf())));

    // the master closes the vote: everybody votes the wolf, the wolf votes f2 -> BALLOT_1
    List<String> everyone = List.of(room.seer(), room.wolf(), room.f1(), room.f2(), room.f3());
    Reply closed = post(room.master(), "/game/actions/" + room.publicId(),
        voteAll(everyone, room.wolf(), room.wolf(), room.f2()));
    assertThat(closed.status()).isEqualTo(200);

    Client afterwards = connect(room.publicId(), null);
    silence(afterwards);
  }

  /** 4: MASTER_FREE: each confirmed vote sends update and then the confirmed votes so far, to the room and to late joiners. */
  @Test
  void masterFreeVotesAreSentToTheRoom() throws Exception {
    String tag = "gsf" + UUID.randomUUID().toString().substring(0, 8);
    String master = tag + "m";
    String seer = tag + "s";
    String wolf = tag + "w";
    String[] farmers = {master, tag + "1", tag + "2", tag + "3", tag + "4"};
    List<String> players = new java.util.ArrayList<>(List.of(seer, wolf));
    players.addAll(List.of(farmers));
    for (String user : players) signup(user);
    String publicId = createGame(master, players, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 5", true);
    Map<String, Role> roles = new HashMap<>();
    roles.put(seer, Role.SEER);
    roles.put(wolf, Role.WOLF);
    for (String farmer : farmers) roles.put(farmer, Role.FARMER);
    assignRoles(publicId, roles);

    // the room is open during the night: one update per confirmed night action
    Client room = connect(publicId, null);
    for (String farmer : farmers) {
      assertThat(post(farmer, "/game/actions/" + publicId, actions(act(farmer, "SLEEP", null))).status()).isEqualTo(200);
      assertThat(json(next(room))).isEqualTo(expected("{\"type\": \"update\"}"));
    }
    assertThat(post(seer, "/game/actions/" + publicId, actions(act(seer, "INVESTIGATE", wolf))).status()).isEqualTo(200);
    assertThat(json(next(room))).isEqualTo(expected("{\"type\": \"update\"}"));
    assertThat(post(wolf, "/game/actions/" + publicId, actions(act(wolf, "MAUL", tag + "1"))).status()).isEqualTo(200);
    assertThat(json(next(room))).isEqualTo(expected("{\"type\": \"update\"}"));
    // the day opens: right after the update, the room gets an empty votes message (resets the displayed votes)
    assertThat(json(next(room))).isEqualTo(expected("{\"type\": \"votes\", \"votes\": {}}"));

    // the seer confirms his vote: update, then the votes so far
    assertThat(post(seer, "/game/actions/" + publicId, votes(seer, wolf)).status()).isEqualTo(200);
    assertThat(json(next(room))).isEqualTo(expected("{\"type\": \"update\"}"));
    assertThat(json(next(room))).isEqualTo(expected("{\"type\": \"votes\", \"votes\": {\"%s\": \"%s\"}}"
        .formatted(seer, wolf)));

    // a second farmer confirms: the room gets both votes
    assertThat(post(tag + "2", "/game/actions/" + publicId, votes(tag + "2", wolf)).status()).isEqualTo(200);
    assertThat(json(next(room))).isEqualTo(expected("{\"type\": \"update\"}"));
    assertThat(json(next(room))).isEqualTo(expected("{\"type\": \"votes\", \"votes\": {\"%s\": \"%s\", \"%s\": \"%s\"}}"
        .formatted(seer, wolf, tag + "2", wolf)));

    // a client connecting now receives the confirmed votes at once
    Client late = connect(publicId, null);
    assertThat(json(next(late))).isEqualTo(expected("{\"type\": \"votes\", \"votes\": {\"%s\": \"%s\", \"%s\": \"%s\"}}"
        .formatted(seer, wolf, tag + "2", wolf)));
  }

  /** 6: MASTER_FREE night: a living wolf's draft reaches the other living wolf only; the seer's draft is ignored. */
  @Test
  void packDraftReachesTheOtherLivingWolfOnly() throws Exception {
    String tag = "gsf" + UUID.randomUUID().toString().substring(0, 8);
    String master = tag + "m";
    String seer = tag + "s";
    String wolf1 = tag + "w1";
    String wolf2 = tag + "w2";
    String[] farmers = {master, tag + "1", tag + "2", tag + "3", tag + "4"};
    List<String> players = new java.util.ArrayList<>(List.of(seer, wolf1, wolf2));
    players.addAll(List.of(farmers));
    for (String user : players) signup(user);
    String publicId = createGame(master, players, "\"WOLF\": 2, \"SEER\": 1, \"FARMER\": 5", true);
    Map<String, Role> roles = new HashMap<>();
    roles.put(seer, Role.SEER);
    roles.put(wolf1, Role.WOLF);
    roles.put(wolf2, Role.WOLF);
    for (String farmer : farmers) roles.put(farmer, Role.FARMER);
    assignRoles(publicId, roles);

    Client w1 = connect(publicId, wolf1);
    Client w2 = connect(publicId, wolf2);
    Client s = connect(publicId, seer);
    Client anonymous = connect(publicId, null);

    w1.send("{\"type\": \"pack\", \"draft\": {\"attack\": \"MAUL\", \"actor\": \"%s\", \"targets\": [\"%s\"]}}".formatted(wolf2, tag + "1"));
    assertThat(json(next(w2))).isEqualTo(expected(("{\"type\": \"pack\", \"round\": 1, \"sender\": \"%s\", "
        + "\"draft\": {\"attack\": \"MAUL\", \"actor\": \"%s\", \"targets\": [\"%s\"]}}").formatted(wolf1, wolf2, tag + "1")));
    silence(w1);
    silence(s);
    silence(anonymous);

    // the seer is not in the pack: his draft goes nowhere
    s.send("{\"type\": \"pack\", \"draft\": {\"attack\": \"MAUL\", \"actor\": \"%s\", \"targets\": [\"%s\"]}}".formatted(seer, tag + "1"));
    silence(w2);
    silence(w1);
  }

  /**
   * 8: the master's night draft (no MASTER_FREE) reaches each session filtered like the log: the seer's INVESTIGATE
   * only himself, the MAUL the wolves; a late wolf gets it; the seer's own draft is ignored; an empty draft clears it.
   */
  @Test
  void masterActionDraftIsFilteredLikeTheLog() throws Exception {
    String tag = "gsf" + UUID.randomUUID().toString().substring(0, 8);
    String master = tag + "m";
    String seer = tag + "s";
    String wolf1 = tag + "w1";
    String wolf2 = tag + "w2";
    String farmer = tag + "1";
    List<String> farmers = List.of(farmer, tag + "2", tag + "3", tag + "4", tag + "5");
    List<String> players = new java.util.ArrayList<>(List.of(seer, wolf1, wolf2));
    players.addAll(farmers);
    signup(master);
    for (String user : players) signup(user);
    String publicId = createGame(master, players, "\"WOLF\": 2, \"SEER\": 1, \"FARMER\": 5", false);
    Map<String, Role> roles = new HashMap<>();
    roles.put(seer, Role.SEER);
    roles.put(wolf1, Role.WOLF);
    roles.put(wolf2, Role.WOLF);
    for (String user : farmers) roles.put(user, Role.FARMER);
    assignRoles(publicId, roles);

    Client m = connect(publicId, master);
    Client w2 = connect(publicId, wolf2);
    Client s = connect(publicId, seer);
    Client f = connect(publicId, farmer);
    Client anonymous = connect(publicId, null);

    String investigate = act(seer, "INVESTIGATE", wolf1);
    String maul = act(wolf1, "MAUL", farmer);
    m.send("{\"type\": \"actions\", \"actions\": [%s, %s]}".formatted(investigate, maul));

    JsonNode toMaster = json(next(m));
    assertNightDraft(toMaster);
    assertThat(toMaster.path("logs").size()).isEqualTo(2);

    // the wolf sees the maul, with the whole pack as actors; the seer's investigation is hidden from him
    JsonNode toWolf = json(next(w2));
    assertNightDraft(toWolf);
    assertThat(toWolf.path("logs").size()).isEqualTo(1);
    JsonNode mauling = toWolf.path("logs").get(0);
    assertThat(mauling.path("type").asString()).isEqualTo("MAUL");
    assertThat(namesOf(mauling.path("actors"))).containsExactlyInAnyOrder(wolf1, wolf2);

    // the seer sees his own investigation, with no answer yet (the draft is not resolved)
    JsonNode toSeer = json(next(s));
    assertNightDraft(toSeer);
    assertThat(toSeer.path("logs").size()).isEqualTo(1);
    assertThat(toSeer.path("logs").get(0).path("type").asString()).isEqualTo("INVESTIGATE");
    assertThat(toSeer.path("logs").get(0).path("seenWolf").isNull()).isTrue();

    // the farmer and the anonymous client see nothing
    JsonNode toFarmer = json(next(f));
    assertNightDraft(toFarmer);
    assertThat(toFarmer.path("logs").size()).isZero();
    JsonNode toAnonymous = json(next(anonymous));
    assertNightDraft(toAnonymous);
    assertThat(toAnonymous.path("logs").size()).isZero();

    // the seer is not the master: his draft goes nowhere
    s.send("{\"type\": \"actions\", \"actions\": [%s]}".formatted(investigate));
    silence(m);
    silence(w2);
    silence(s);
    silence(f);
    silence(anonymous);

    // a wolf who connects now gets this night's draft
    Client lateWolf = connect(publicId, wolf2);
    JsonNode late = json(next(lateWolf));
    assertNightDraft(late);
    assertThat(late.path("logs").size()).isEqualTo(1);
    assertThat(late.path("logs").get(0).path("type").asString()).isEqualTo("MAUL");

    // the master takes the pick back: an empty draft clears the arrows of everybody
    m.send("{\"type\": \"actions\", \"actions\": []}");
    for (Client client : List.of(m, w2, s, f, anonymous, lateWolf)) {
      JsonNode cleared = json(next(client));
      assertNightDraft(cleared);
      assertThat(cleared.path("logs").size()).isZero();
    }
  }

  /** 9: a night PLAGUE draft (the anointing not yet closed) reaches the spreader and the master, never a farmer. */
  @Test
  void nightPlagueDraftIsHiddenFromAFarmer() throws Exception {
    String tag = "gsf" + UUID.randomUUID().toString().substring(0, 8);
    String master = tag + "m";
    String spreader = tag + "s";
    String wolf = tag + "w";
    String farmer = tag + "1";
    List<String> farmers = List.of(farmer, tag + "2", tag + "3", tag + "4");
    List<String> players = new java.util.ArrayList<>(List.of(spreader, wolf));
    players.addAll(farmers);
    signup(master);
    for (String user : players) signup(user);
    String publicId = createGame(master, players, "\"WOLF\": 1, \"PLAGUE_SPREADER\": 1, \"FARMER\": 4", false);
    Map<String, Role> roles = new HashMap<>();
    roles.put(spreader, Role.PLAGUE_SPREADER);
    roles.put(wolf, Role.WOLF);
    for (String user : farmers) roles.put(user, Role.FARMER);
    assignRoles(publicId, roles);

    Client m = connect(publicId, master);
    Client sp = connect(publicId, spreader);
    Client f = connect(publicId, farmer);

    m.send("{\"type\": \"actions\", \"actions\": [%s]}".formatted(act(spreader, "PLAGUE", farmers.get(1))));

    JsonNode toMaster = json(next(m));
    assertNightDraft(toMaster);
    assertThat(toMaster.path("logs").size()).isEqualTo(1);
    JsonNode toSpreader = json(next(sp));
    assertNightDraft(toSpreader);
    assertThat(toSpreader.path("logs").size()).isEqualTo(1);
    JsonNode toFarmer = json(next(f));
    assertNightDraft(toFarmer);
    assertThat(toFarmer.path("logs").size()).isZero();
  }

  /** An actions message of round 1, in the night. */
  private void assertNightDraft(JsonNode message) {
    assertThat(message.path("type").asString()).isEqualTo("actions");
    assertThat(message.path("round").asInt()).isEqualTo(1);
    assertThat(message.path("subphase").asString()).isEqualTo("NIGHT");
  }

  private static List<String> namesOf(JsonNode array) {
    List<String> names = new java.util.ArrayList<>();
    array.forEach(node -> names.add(node.asString()));
    return names;
  }

  /**
   * 7: MASTER_FREE day vote: a living voter's draft reaches the room (not his own sessions); a dead player votes in VOTE;
   * a draft for himself, for a dead player, or from a spectator goes nowhere.
   */
  @Test
  void voteDraftIsLiveForTheOthersInMasterFree() throws Exception {
    String tag = "gsf" + UUID.randomUUID().toString().substring(0, 8);
    String master = tag + "m";
    String seer = tag + "s";
    String wolf = tag + "w";
    String dead = tag + "1";
    String[] farmers = {master, dead, tag + "2", tag + "3", tag + "4"};
    List<String> players = new java.util.ArrayList<>(List.of(seer, wolf));
    players.addAll(List.of(farmers));
    for (String user : players) signup(user);
    String publicId = createGame(master, players, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 5", true);
    Map<String, Role> roles = new HashMap<>();
    roles.put(seer, Role.SEER);
    roles.put(wolf, Role.WOLF);
    for (String farmer : farmers) roles.put(farmer, Role.FARMER);
    assignRoles(publicId, roles);

    // the night: the farmers sleep, the seer looks, the wolf mauls the farmer `dead`: the day vote opens
    for (String farmer : farmers) {
      assertThat(post(farmer, "/game/actions/" + publicId, actions(act(farmer, "SLEEP", null))).status()).isEqualTo(200);
    }
    assertThat(post(seer, "/game/actions/" + publicId, actions(act(seer, "INVESTIGATE", wolf))).status()).isEqualTo(200);
    assertThat(post(wolf, "/game/actions/" + publicId, actions(act(wolf, "MAUL", dead))).status()).isEqualTo(200);

    Client room = connect(publicId, null);
    Client seerWs = connect(publicId, seer);
    Client deadWs = connect(publicId, dead);
    Client spectator = connect(publicId, null);
    // every connect gets the confirmed votes first (none yet)
    String none = "{\"type\": \"votes\", \"votes\": {}}";
    for (Client c : List.of(room, seerWs, deadWs, spectator)) assertThat(json(next(c))).isEqualTo(expected(none));

    // the seer votes for the wolf: everybody but the seer gets it
    String seerVote = "{\"type\": \"vote\", \"round\": 1, \"subphase\": \"VOTE\", \"sender\": \"%s\", \"target\": \"%s\"}".formatted(seer, wolf);
    seerWs.send("{\"type\": \"vote\", \"target\": \"%s\"}".formatted(wolf));
    for (Client c : List.of(room, deadWs, spectator)) assertThat(json(next(c))).isEqualTo(expected(seerVote));
    silence(seerWs);

    // the dead farmer votes in VOTE: the seer and the room get it, his own sessions do not
    String deadVote = "{\"type\": \"vote\", \"round\": 1, \"subphase\": \"VOTE\", \"sender\": \"%s\", \"target\": \"%s\"}".formatted(dead, seer);
    deadWs.send("{\"type\": \"vote\", \"target\": \"%s\"}".formatted(seer));
    for (Client c : List.of(room, seerWs, spectator)) assertThat(json(next(c))).isEqualTo(expected(deadVote));
    silence(deadWs);

    // refused: a vote for oneself, a vote for a dead player, and a spectator's draft: nobody gets anything
    seerWs.send("{\"type\": \"vote\", \"target\": \"%s\"}".formatted(seer));
    seerWs.send("{\"type\": \"vote\", \"target\": \"%s\"}".formatted(dead));
    spectator.send("{\"type\": \"vote\", \"target\": \"%s\"}".formatted(wolf));
    for (Client c : List.of(room, seerWs, deadWs, spectator)) silence(c);

    // a null target is a draft with no choice: it is relayed as null
    seerWs.send("{\"type\": \"vote\", \"target\": null}");
    assertThat(json(next(room))).isEqualTo(expected(
        "{\"type\": \"vote\", \"round\": 1, \"subphase\": \"VOTE\", \"sender\": \"%s\", \"target\": null}".formatted(seer)));

    // a late joiner gets the confirmed votes (none yet), then the last draft of each voter (the seer's null, the dead farmer's vote)
    Client late = connect(publicId, null);
    assertThat(json(next(late))).isEqualTo(expected(none));
    assertThat(List.of(json(next(late)), json(next(late)))).containsExactlyInAnyOrder(
        expected(deadVote),
        expected("{\"type\": \"vote\", \"round\": 1, \"subphase\": \"VOTE\", \"sender\": \"%s\", \"target\": null}".formatted(seer)));
    silence(late);
  }

  /** 5: an unknown game: the server closes the handshake's socket with 1003 (NOT_ACCEPTABLE). */
  @Test
  void unknownGameIsClosedWithNotAcceptable() throws Exception {
    Client client = connect("doesnotexist", null);
    CloseStatus status = client.closes.poll(5, TimeUnit.SECONDS);
    assertThat(status).as("the server closes the socket").isNotNull();
    assertThat(status.getCode()).isEqualTo(NOT_ACCEPTABLE);
  }

  /** 6: an Origin of another site is refused at the handshake (403); the same server accepts its own origin. */
  @Test
  void foreignOriginHandshakeIsRejected() throws Exception {
    String tag = "gsf" + UUID.randomUUID().toString().substring(0, 8);
    String master = tag + "m";
    List<String> players = List.of(tag + "s", tag + "w", tag + "1", tag + "2", tag + "3");
    for (String user : players) signup(user);
    signup(master);
    String publicId = createGame(master, players, "\"WOLF\": 1, \"SEER\": 1, \"FARMER\": 3", false);

    WebSocketHttpHeaders foreign = new WebSocketHttpHeaders();
    foreign.setOrigin("http://evil.example.com");
    Client rejected = new Client();
    CompletableFuture<WebSocketSession> handshake =
        ws.execute(rejected, foreign, URI.create("ws://localhost:" + port + "/gameWS/" + publicId));
    assertThatThrownBy(() -> handshake.get(5, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class)
        .satisfies(e -> assertThat(e.getCause().getMessage()).contains("403"));

    // control: the same room, with the server's own origin, connects
    Client accepted = connect(publicId, null);
    assertThat(accepted.session.isOpen()).isTrue();
  }
}
