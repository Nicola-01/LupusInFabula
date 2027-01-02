package dev.busato.lupus.controller;

import dev.busato.lupus.dto.ActionsResponse;
import dev.busato.lupus.dto.ConfigurationResponse;
import dev.busato.lupus.dto.CreateGameRequest;
import dev.busato.lupus.dto.CreateGameResponse;
import dev.busato.lupus.dto.GameCommandRequest;
import dev.busato.lupus.dto.GamePlayerResponse;
import dev.busato.lupus.dto.GameStatusResponse;
import dev.busato.lupus.dto.GameSummaryResponse;
import dev.busato.lupus.dto.InsightsResponse;
import dev.busato.lupus.dto.LiveGameResponse;
import dev.busato.lupus.dto.LogEntryResponse;
import dev.busato.lupus.dto.MarksResponse;
import dev.busato.lupus.dto.PlayRequest;
import dev.busato.lupus.dto.PlayResponse;
import dev.busato.lupus.dto.SettingResponse;
import dev.busato.lupus.dto.VillageResponse;
import dev.busato.lupus.security.PlayerPrincipal;
import dev.busato.lupus.service.GameCommandService;
import dev.busato.lupus.service.GamePlayService;
import dev.busato.lupus.service.GameService;
import dev.busato.lupus.service.GameViewService;
import dev.busato.lupus.service.InsightService;
import dev.busato.lupus.service.MarkService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Games: settings, creation, the list of the user's games, the village page and the read-only game views.
 * Paths are explicit (no class-level prefix).
 */
@RestController
@RequiredArgsConstructor
public class GameController {

  private final GameService gameService;
  private final GameViewService gameViewService;
  private final GamePlayService gamePlayService;
  private final GameCommandService gameCommandService;
  private final InsightService insightService;
  private final MarkService markService;

  @GetMapping("/game/settings")
  public ResponseEntity<List<SettingResponse>> settings() {
    return ResponseEntity.ok(gameService.settings());
  }

  @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Game created; Location header points to /village/{publicId}")
  @PostMapping("/game/create")
  public ResponseEntity<CreateGameResponse> create(
      @AuthenticationPrincipal PlayerPrincipal me, @Valid @RequestBody CreateGameRequest body) {
    CreateGameResponse created = gameService.create(me.id(), body);
    return ResponseEntity.created(URI.create("/village/" + created.publicId())).body(created);
  }

  @GetMapping("/game/list")
  public ResponseEntity<List<GameSummaryResponse>> list(@AuthenticationPrincipal PlayerPrincipal me) {
    return ResponseEntity.ok(gameService.list(me.id()));
  }

  @GetMapping("/api/village/{publicId}")
  public ResponseEntity<VillageResponse> village(
      @AuthenticationPrincipal PlayerPrincipal me, @PathVariable String publicId) {
    return ResponseEntity.ok(gameService.village(me.id(), publicId));
  }

  // One URL per resource: the answer depends on who asks, so there are no /master variants as in the old API.
  @GetMapping("/game/status/{publicId}")
  public ResponseEntity<GameStatusResponse> status(@PathVariable String publicId) {
    return ResponseEntity.ok(gameViewService.status(publicId));
  }

  // the same URL as the GET above, the POST sends a command (end, rewind, timer, skip the first vote, timeout)
  @PostMapping("/game/status/{publicId}")
  @PreAuthorize("@gameAccess.canCommand(#publicId, #body.command(), principal)")
  public ResponseEntity<GameStatusResponse> command(
      @PathVariable String publicId, @Valid @RequestBody GameCommandRequest body) {
    return ResponseEntity.ok(gameCommandService.command(publicId, body));
  }

  // public: an anonymous caller has no principal (null), so he is a spectator
  @GetMapping("/game/players/{publicId}")
  public ResponseEntity<List<GamePlayerResponse>> players(
      @AuthenticationPrincipal PlayerPrincipal me, @PathVariable String publicId) {
    return ResponseEntity.ok(gameViewService.players(me == null ? null : me.id(), publicId));
  }

  // public: the log filtered per viewer (anonymous = passer-by, sees only the day); the game must exist (404)
  @GetMapping("/game/logs/{publicId}")
  public ResponseEntity<List<LogEntryResponse>> log(
      @AuthenticationPrincipal PlayerPrincipal me, @PathVariable String publicId) {
    return ResponseEntity.ok(gameViewService.log(me == null ? null : me.id(), publicId));
  }

  // public: the marks the viewer may read (anonymous and spectators: none, unless the game is over); the game must exist (404)
  @GetMapping("/game/marks/{publicId}")
  public ResponseEntity<MarksResponse> marks(
      @AuthenticationPrincipal PlayerPrincipal me, @PathVariable String publicId) {
    return ResponseEntity.ok(markService.marks(me == null ? null : me.id(), publicId));
  }

  // login required (the /game/** rule): the answers the viewer may read (his own; everybody's for the master or after the end)
  @GetMapping("/game/insights/{publicId}")
  public ResponseEntity<InsightsResponse> insights(
      @AuthenticationPrincipal PlayerPrincipal me, @PathVariable String publicId) {
    return ResponseEntity.ok(insightService.insights(me.id(), publicId));
  }

  @GetMapping("/game/configuration/{publicId}")
  public ResponseEntity<ConfigurationResponse> configuration(@PathVariable String publicId) {
    return ResponseEntity.ok(gameViewService.configuration(publicId));
  }

  @GetMapping("/game/live")
  public ResponseEntity<List<LiveGameResponse>> live() {
    return ResponseEntity.ok(gameViewService.live());
  }

  // the master, or in MASTER_FREE any seated player; the SpEL runs before the body, a missing game gives 404 from the service
  @GetMapping("/game/actions/{publicId}")
  @PreAuthorize("@gameAccess.canPlay(#publicId, principal)")
  public ResponseEntity<ActionsResponse> options(
      @AuthenticationPrincipal PlayerPrincipal me, @PathVariable String publicId) {
    return ResponseEntity.ok(gamePlayService.options(publicId, me));
  }

  // the same URL as the GET above, the other method: what to send now, then the POST sends it (a confirmation in MASTER_FREE)
  @PostMapping("/game/actions/{publicId}")
  @PreAuthorize("@gameAccess.canPlay(#publicId, principal)")
  public ResponseEntity<PlayResponse> play(
      @AuthenticationPrincipal PlayerPrincipal me, @PathVariable String publicId, @Valid @RequestBody PlayRequest body) {
    return ResponseEntity.ok(gamePlayService.play(publicId, body, me));
  }
}
