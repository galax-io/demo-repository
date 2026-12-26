# Explanation: Focusing Comments on Galaxio Features

`demo-repository` is an educational project focused on user-facing Galaxio load-testing features. Readers open this repository to learn how Picatinny, the protocol plugins, `sbt-schema-registry-plugin`, the runtime image, and `galaxio report gatling` work together — not to read narration of generic Gatling syntax.

## What gets a comment

Comment how each user-facing Galaxio feature works and why it is configured this way:

- **Picatinny:** `SimulationConfig` runtime `-D` overrides, `GeneratedFeeder` / `Faker`, `Utility.banner` wired through `logback.xml`, and the features `MixedLoad` shows (external feeders, body templates, JWT, YAML profile, transactions, Redis, `SessionStorage`).
- **`gatling-jdbc-plugin`:** one-off `andThen` table setup, `.protocolBuilder`, and checking read-back values inside `.check(allResults.transform(...))`.
- **`gatling-kafka-plugin` and `sbt-schema-registry-plugin`:** `requestReply` correlation and `auto.offset.reset=latest`, why `confluentAvro` excludes `kafka-clients`, lazy `avroSerde.configure`, `auto.register.schemas=false`, and registering/downloading schemas via sbt tasks.
- **`gatling-amqp-plugin`:** `requestReply` `messageId` correlation, `autoDelete = false`, and `replyTimeout`.
- **Stand and selector:** `-Dprotocols` lazy selection, `kafka-avro` kept outside `all`, `name: gatling-demo` for runtime-container networking, Kafka dual `HOST`/`INTERNAL` listeners, and `writers = [console, file]` feeding `galaxio report gatling`.

## What does not get a comment

- Individual standard Gatling actions (`http`, `exec`, `status`, `jsonPath`, `csv`, `repeat`, open-injection steps).
- Per-service Docker Compose boilerplate or obvious build lines (`GatlingPlugin`, `janino`, `-Xfatal-warnings`).
- Trivial wrappers, imports, and getters.

## What comments must not do

- They do not hide a hack or a workaround. A workaround is removed once a `galax-io` capability replaces it, not explained away.
- They do not repeat the code word for word.

## Keeping comments true

A comment changes in the same commit as the feature it describes. Snippets quoted in `docs/` stay verbatim excerpts of the file, comments included, so a changed comment means the page is updated too.

The rule is part of the repository constitution (Principle X) and of [CONTRIBUTING.md](../../CONTRIBUTING.md).
