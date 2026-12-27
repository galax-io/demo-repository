# How-to: Troubleshoot the Local Stand

## Occupied Ports (Port Already in Use)

If `docker compose up` fails because a port is already bound on `127.0.0.1` (`8080`, `5432`, `9092`, `8081`, `8082`, `5672`, `15672`, `6379`, `8200`, or `8443`), identify the process holding the port:

```bash
lsof -nP -iTCP:8080 -sTCP:LISTEN
```

On Linux, you can also use:

```bash
ss -tlnp | grep :8080
```

Stop the conflicting service or remove an old Compose stack:

```bash
docker compose --profile all down -v
```

## Permission Denied in `target/` (UID `65532`)

The runtime image of the `runner` service runs as UID `65532`. If `sbt` or `galaxio` cannot create files under `target/`, grant write permissions before launching the container and include `umask 000` inside the container command:

```bash
chmod -R a+rwX .
```

See [Run in the Runtime Image](run-in-runtime-image.md).

## Slow Runs or Architecture Warning on `arm64`

The `sbt` image of the `runner` service runs natively on `arm64` since `17-0.11.0`. If Docker warns about the platform or the run is slow, the tag in your `docker-compose.yml` is older, or you use the Maven or Gradle image, which is published for `linux/amd64` only. Emulation slows the start of the JVM and the compilation.

## First Run Downloads Dependencies

The runtime image cache is pre-warmed with different `sbt` and `gatling-sbt` versions than this repository pins (`sbt 1.12.15`, `gatling-sbt 4.19.1`). On the first run, `sbt` downloads the launcher, plugins, and dependencies from Maven Central and `https://packages.confluent.io/maven/`. Wait for downloads to finish and make sure the container can reach both repositories.

## Downloaded Avro Schema Missing

If `-Dprotocols=kafka-avro` fails with `Downloaded Avro schema not found`, register and download the schema first:

```bash
sbt "Compile / schemaRegistryRegister" "Compile / schemaRegistryDownload"
```

See [Register, Download, and Evolve Avro Schemas](avro-schema-registry.md).

## Kafka Connection Refused from Inside the Runtime Container

Use `-DkafkaUrl=kafka:19092` inside the `gatling-demo_default` Compose network and `-DkafkaUrl=localhost:9092` from the host. The broker advertises separate listeners (`INTERNAL://kafka:19092` and `HOST://localhost:9092`).

## Reply Timeout in RabbitMQ

If a run ends with a failed `AMQP order round trip` and the error `Reply timeout after …ms`, the message was most likely delivered: `gatling-amqp-plugin` `1.4.0` sometimes loses a reply that comes back very fast ([fix](https://github.com/galax-io/gatling-amqp-plugin/pull/173), not released yet). Run the simulation again. If every request fails, check that `rabbitmq` is healthy:

```bash
docker compose --profile all ps
```

## Project Generated from OpenAPI

These are known defects of `galaxio generate swagger` in `galaxio` `0.23.0`. Fixes come with a later version.

| Works now | Expected | What to do |
| --- | --- | --- |
| Variables are written as `${orderId}`, and Gatling 3.13 sends this text as it is | `#{orderId}` | Replace `${...}` with `#{...}` in `cases/` and `resources/bodies/` |
| `Debug` and `Stability` send only `GET /` of the template, and pass without a single request of the description | They run the generated scenario | Replace `HttpScenario()` with the generated one, for example `ShopScenario()` |
| An `operationId` that is a Scala keyword, such as `type`, gives code that does not compile | A valid name | Rename the request in `cases/` and `scenarios/` |
| Bodies of forms (`application/x-www-form-urlencoded`, `multipart/form-data`) are sent as JSON | A form | Write the request with `formParam` or `bodyPart` |
| Cookie parameters are left out without a message | A cookie or a warning | Add the cookie by hand |
| Generating again into the project: `suffix` adds second copies of the same classes, and the project does not compile; `merge` puts conflict markers into every file, also an unchanged one; `overwrite` replaces your changes | Only what is new is added | Generate into a separate directory and copy the new requests, as in [Turn an OpenAPI Description into a Load Test](../tutorials/openapi.md#6-follow-a-change-of-the-api) |
