# config

## springdoc e OpenAPI

**OpenAPI** è il formato standard (YAML/JSON) che descrive un'API REST: percorsi, metodi, parametri, schemi JSON, codici di risposta, schemi di sicurezza. **springdoc** è la libreria che, all'avvio, legge i controller Spring e genera questa descrizione automaticamente, senza annotazioni obbligatorie.

- **Spec JSON**: `http://localhost:9090/v3/api-docs` (YAML: `/v3/api-docs.yaml`).
- **Swagger UI** (interfaccia per provare le chiamate): `http://localhost:9090/swagger-ui.html`.
- Entrambi sono pubblici: `SecurityConfig` ha `anyRequest().permitAll()` come ultima regola.

`OpenApiConfig` imposta titolo, versione, descrizione e lo schema di sicurezza `cookieAuth` (cookie `JSESSIONID`), che springdoc mostra nella spec.

### Rigenerare `docs/openapi.yaml`

Il file `backend/docs/openapi.yaml` è una copia della spec per il frontend. Va rigenerata quando cambia l'API:

1. avviare il db (`docker compose up -d` in `backend/`) e l'app (`./mvnw spring-boot:run`);
2. `curl -s localhost:9090/v3/api-docs.yaml -o docs/openapi.yaml`.

`springdoc.writer-with-order-by-keys=true` (in `application.properties`) ordina le chiavi, così i diff sono stabili.

### Campi obbligatori e nullable

I tipi TypeScript del frontend sono generati dalla spec, quindi la spec deve dire il vero su due cose:

- **`required`**: in ogni schema `*Response` tutti i campi sono obbligatori, perché il record viene
  sempre serializzato con tutti i campi. Fanno eccezione quelli con `@JsonInclude(NON_NULL/NON_EMPTY)`,
  che Jackson può omettere (es. `ProfileResponse.email`): quelli sono opzionali. Il controllo è fatto
  da `requiredResponseFields`, un `OpenApiCustomizer` che legge i campi con la reflection.
- **`nullable`**: i campi che possono valere `null` (es. `GameStatusResponse.winner`) hanno
  `@io.swagger.v3.oas.annotations.media.Schema(nullable = true)` nel record. In OpenAPI 3.1 diventano
  `type: [string, "null"]`, quindi il generatore TypeScript produce `string | null`.
  L'annotazione `@org.jspecify.annotations.Nullable` **non** basta con springdoc 3.2.1: la spec non cambia.
