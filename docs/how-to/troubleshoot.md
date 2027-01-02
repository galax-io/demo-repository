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

The `sbt` image of the `runner` service runs natively on `arm64` since `17-0.11.0`, the Maven and Gradle images since `17-0.12.0`. If Docker warns about the platform or the run is slow, the tag you use is older, or you pass `--platform linux/amd64`. Emulation slows the start of the JVM and the compilation.

## First Run Downloads Dependencies

The runtime image cache is pre-warmed with different `sbt` and `gatling-sbt` versions than this repository pins (`sbt 2.1.4`, `gatling-sbt 4.19.1`). On the first run, `sbt` downloads the launcher, plugins, and dependencies from Maven Central and `https://packages.confluent.io/maven/`. Wait for downloads to finish and make sure the container can reach both repositories.

## Downloaded Avro Schema Missing

If `-Dprotocols=kafka-avro` fails with `Downloaded Avro schema not found`, register and download the schema first:

```bash
sbt schemaRegistryRegister schemaRegistryDownload
```

See [Register, Download, and Evolve Avro Schemas](avro-schema-registry.md).

## Kafka Connection Refused from Inside the Runtime Container

Use `-DkafkaUrl=kafka:19092` inside the `gatling-demo_default` Compose network and `-DkafkaUrl=localhost:9092` from the host. The broker advertises separate listeners (`INTERNAL://kafka:19092` and `HOST://localhost:9092`).

## Reply Timeout in RabbitMQ

If a run ends with a failed `AMQP order round trip` and the error `Reply timeout after …ms`, no reply came back in time. Check that `rabbitmq` is healthy:

```bash
docker compose --profile all ps
```

## Project Generated from OpenAPI

`Debug` of a new project often fails at first: it passes only when every request of the description succeeds, and `galaxio` does not know every value. The same goes for a project from a HAR recording or a Postman collection.

| What you see | Why | What to do |
| --- | --- | --- |
| `Missing required simulation config value: token`, and no request is sent | A project from a recording or a collection sends the authorization of its source, and the run has no value for it | Set the variable that `simulation.conf` reads the named setting from, here `TOKEN`, as in [Add a Browser Recording to a Load Test](../tutorials/har.md#3-pass-the-token) |
| `No attribute named 'orderId' is defined`, and fewer successful requests than `Debug` asks for | The description has no value for `orderId`, so the request was not sent | Fill in the lines marked `TODO` in `feeders/`, or save the value from an earlier answer, as in [Turn an OpenAPI Description into a Load Test](../tutorials/openapi.md#3-connect-the-requests) |
| A request fails with `400`, `404`, or `422` | Its value is `made up from the type`, and the service refuses it | Replace the value in `feeders/`, or add an `example` to the description before you generate |
| Fewer successful requests than `Debug` asks for, and no other error | `Debug` stopped after `testDuration`, 5 seconds in a new project | Add `-DtestDuration="1 minute"` to the `sbt` command |
| `warning: template gatling/scala-sbt has no inputs ScenarioObject, …` from `galaxio` | The template is older than `galaxio`: its simulations send only `GET /` | Generate with the published template, without `--registry`, or put the generated scenario into the simulations |
| Another `warning:` from `galaxio` that names a request | This part of the description is not generated | Add it to the request by hand |
| `InvalidPathException: Malformed input or input contains unmappable characters` from `sbt` | The description has names in letters outside ASCII, and the locale is not UTF-8 | Run `sbt` with `LC_ALL=C.UTF-8` |
| Variables are written as `${orderId}`, or `Debug` sends only `GET /` without that warning | The project comes from `galaxio` `0.24.0` or older | Run `galaxio update` and generate the project again |
