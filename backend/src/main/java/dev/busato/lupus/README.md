# `dev.busato.lupus` — radice dell'applicazione

Qui c'è `LupusApplication`, il punto di partenza. Ogni sotto-cartella è uno **strato**
dell'applicazione e ha il suo README.

```
HTTP ──► controller ──► service ──► repository ──► database
            │              │             │
           dto ◄─ mappers ─┘           model (@Entity)
```

| Cartella      | Contiene                                      | Annotazione principale |
|---------------|-----------------------------------------------|------------------------|
| `controller/` | endpoint HTTP                                 | `@RestController`      |
| `service/`    | logica di business, transazioni               | `@Service`             |
| `repository/` | accesso al database                           | `@Repository`          |
| `model/`      | entity JPA = tabelle                          | `@Entity` (non è un bean) |
| `dto/`        | JSON in ingresso/uscita                       | `record` (non è un bean) |
| `mappers/`    | conversione entity → DTO                      | `@Component`           |
| `websocket/`  | avvisi in tempo reale alla partita (`/gameWS/`) | `@Component` + `WebSocketConfig` |
| `security/`   | login, sessione, remember-me, CSRF, `SecurityFilterChain` | `@Configuration` |
| `exceptions/` | eccezioni di dominio (`ErrorResponseException`) | estende l'eccezione Spring |

Regola: ogni strato chiama solo quello sotto. Il controller non tocca il repository, il
repository non sa nulla di HTTP.

---

## Cos'è un bean

Un **bean** è un oggetto **creato e gestito da Spring**, invece che da te con `new`.

All'avvio Spring crea un contenitore (*ApplicationContext*) e ci mette dentro un'istanza di ogni
classe registrata. Quando una classe ha bisogno di un'altra la chiede nel costruttore e Spring
gliela passa: è la **dependency injection**.

```java
@Service
@RequiredArgsConstructor           // Lombok: costruttore con i campi final
public class RoleService {
  private final RoleMapper roleMapper;           // ← Spring passa il bean
}
```

Nessuno scrive mai `new RoleService(...)`: all'avvio Spring risolve le dipendenze nell'ordine
giusto (prima repository e mapper, poi service, poi controller).

### Come si registra un bean

1. **Annotazione sulla classe**, trovata automaticamente:
   `@Component`, `@Service`, `@Repository`, `@RestController`, `@Configuration`.
   Sono tutte varianti di `@Component`; il nome dice lo strato a chi legge (e alcune aggiungono
   comportamento, es. `@Repository` traduce le eccezioni SQL).
2. **Metodo `@Bean` in una classe `@Configuration`**: per oggetti di librerie esterne, che non
   puoi annotare. Es. `@Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }`
   (ora esiste davvero: è in `security/SecurityConfig`, insieme agli altri bean di sicurezza).
3. **Auto-configurazione di Spring Boot**: in base alle dipendenze del `pom.xml` Boot crea da solo
   `DataSource`, Jackson (`ObjectMapper`), Tomcat, il `TransactionManager`... Non li dichiari ma
   puoi farteli iniettare.

### Come Spring trova le classi: `@SpringBootApplication`

`@SpringBootApplication` = `@Configuration` + `@EnableAutoConfiguration` + `@ComponentScan`.
`@ComponentScan` cerca bean **in questo package e nei sotto-package**. Per questo
`LupusApplication` sta qui alla radice, e ogni nuova classe va in `dev.busato.lupus.qualcosa`:
una classe fuori da qui non viene trovata, senza nessun errore.

### Cose da sapere

- **Singleton**: di default c'è **una sola istanza** di ogni bean, condivisa da tutte le
  richieste (che arrivano su thread diversi). Quindi un bean non deve salvare nei campi dati di
  una singola richiesta: solo dipendenze `final`.
- **Proxy**: `@Transactional`, `@PreAuthorize`, `@Cacheable`, `@Async` funzionano perché Spring
  mette davanti al bean un oggetto "proxy" che fa il lavoro extra (apre la transazione, controlla
  i permessi) e poi chiama il metodo vero. Conseguenze:
  - su un oggetto creato con `new` queste annotazioni **non fanno niente**;
  - un metodo che chiama un altro metodo **della stessa classe** salta il proxy (`this.metodo()`),
    quindi l'annotazione del secondo metodo viene ignorata.
- **Iniezione dal costruttore** (`private final` + `@RequiredArgsConstructor`) è il modo
  consigliato: le dipendenze sono obbligatorie, immutabili e nei test le passi a mano o con
  Mockito. Evita `@Autowired` sui campi.
- **Dipendenze circolari** (A ha bisogno di B e B di A) fanno fallire l'avvio: è un segnale che
  la logica va spostata.
- Cosa **non** è un bean: entity (`model/`) e DTO (`dto/`). Sono dati, ne crei quanti ne servono
  con `new` / builder / Hibernate.

### Nei test

- Test unitario (`@ExtendWith(MockitoExtension.class)`): niente Spring, niente bean. Crei la
  classe con `@InjectMocks` passandole `@Mock`. Veloce.
- `@WebMvcTest`, `@DataJpaTest`: Spring crea **solo** i bean di uno strato.
- `@SpringBootTest`: Spring crea **tutti** i bean, come all'avvio vero (serve il database).
- `@MockitoBean`: sostituisce un bean del contesto con un mock.

---

## Log

Il progetto usa **SLF4J** (l'API con cui scrivi i log nel codice) e **Logback** (l'implementazione
che li stampa). Logback è il default di Spring Boot: arriva con `spring-boot-starter`, non si
aggiunge nessuna dipendenza. Il vecchio backend (`src/`) usava log4j2, aggiunto a mano; qui non
serve.

```java
@Slf4j                                   // Lombok: crea  private static final Logger log = ...
@Service
public class AuthService {
  public void signup(SignupRequest request) {
    // ...
    log.info("Signup: {}", request.username());
  }
}
```

- **Livelli**, dal più grave: `ERROR` (qualcosa è rotto, c'è uno stack trace), `WARN` (anomalia
  prevista, es. login sbagliato), `INFO` (fatti normali e importanti, es. signup o logout),
  `DEBUG` (dettagli per lo sviluppo), `TRACE` (tutto, rumoroso).
- **Soglia per pacchetto** in `application.properties`: `logging.level.dev.busato.lupus=INFO`
  stampa INFO e superiori di tutto il nostro codice; i pacchetti di Spring e Hibernate restano al
  loro default.
- **Placeholder `{}`**, non concatenazione: `log.info("Signup: {}", x)` costruisce la stringa solo
  se il livello è attivo. `"Signup: " + x` la costruisce sempre, anche quando il log è spento.
- **Mai** password, hash, cookie, token CSRF o token JWT nei log. Un log finisce in file, console,
  sistemi di raccolta: tutto ciò che ci scrivi lì è visibile a chi legge i log.
- **Solo console**: il log va sullo standard output. Con Docker lo legge `docker logs`. Se un
  giorno serve un file, basta `logging.file.name` (non lo usiamo ora).

Il contesto della richiesta (utente e IP) non si passa come parametro: sta nell'**MDC**, vedi
`security/README.md`, sezione "Log di sicurezza".

## WebSocket: come funziona

**Il problema.** HTTP va in una sola direzione: il client chiede, il server risponde, la connessione
finisce. Il server non può avvisare il client di sua iniziativa ("il master ha chiuso la notte").
Le alternative sarebbero chiedere ogni pochi secondi (*polling*: tante richieste inutili) o tenere
aperta una connessione su cui anche il server possa scrivere: il WebSocket.

**La connessione.**
1. Il browser fa una richiesta HTTP normale a `ws://host/gameWS/{id}` con l'header
   `Upgrade: websocket` (*handshake*). Essendo HTTP, porta i cookie: Spring Security sa chi è l'utente.
2. Il server risponde `101 Switching Protocols`: da quel momento la stessa connessione TCP non è più
   HTTP ma un canale **a due vie**, aperto finché uno dei due la chiude.
3. Entrambi possono mandare **messaggi** (testo o binario) quando vogliono. Lato browser:
   `new WebSocket(url)`, `socket.onmessage = e => ...`, `socket.send("...")`. Lato server un handler
   con `afterConnectionEstablished`, `handleTextMessage`, `afterConnectionClosed`.

Il WebSocket trasporta solo messaggi "nudi": cosa c'è dentro e a chi mandarli lo decide l'applicazione.

**WebSocket semplice o STOMP.**
- *Semplice*: lavoriamo direttamente sui messaggi. Il server tiene l'elenco delle connessioni aperte
  per ogni partita (una "stanza") e, quando la partita cambia, scrive `#update` a ognuna. Il formato
  dei messaggi lo inventiamo noi (qui stringhe come `#update`).
- *STOMP* è un protocollo **sopra** il WebSocket (come HTTP sta sopra TCP): aggiunge comandi
  `SUBSCRIBE /topic/game/abc`, `SEND`, destinazioni, intestazioni. Spring con STOMP fa da *broker*:
  gestisce lui iscrizioni e smistamento, si scrive `convertAndSend("/topic/game/abc", ...)`. In cambio
  il client deve parlare STOMP (una libreria JS) e c'è più configurazione. Conviene con tanti canali e
  tipi di messaggio; a noi basta "ricarica", quindi WebSocket semplice.

**Il nostro uso: il socket avvisa, i dati arrivano dalle GET.** Il server manda solo `#update`, il
client ricarica `status`, `players`, `actions`, `logs`. Così il socket non deve sapere cosa può vedere
ognuno: lo decidono già le GET, che filtrano per chi chiede.
