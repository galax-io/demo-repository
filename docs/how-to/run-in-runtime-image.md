# How-to: Run in the Runtime Image

You can run every simulation and inspect results with `galaxio report gatling` without installing JDK 17, `sbt`, or `galaxio` locally by using the Galaxio runtime image through the `runner` service of [docker-compose.yml](../../docker-compose.yml), which is the only place the tag of the stand is written.

The image is not required: see [how to use your own image or `sbt`](../tutorials/setup.md#use-your-own-tools).

## What Is Inside the Image

- JDK 17
- `galaxio` CLI, in the version that the release of the image ships (`galaxio version` prints it)
- Non-root user UID `65532`
- Entrypoint `/bin/bash -c`
- Pre-warmed `sbt` and Maven/Coursier caches (note: the image cache uses different `sbt` and `gatling-sbt` versions than this repository, so the first run downloads `sbt 1.12.15`, `gatling-sbt 4.19.1`, and any uncached dependencies)
- `git`
- Published for `linux/amd64` and `linux/arm64`

## Host Permissions for UID `65532`

Because the container runs as UID `65532`, it must be able to write to `target/` inside the bind-mounted workspace. Grant write permissions before starting the container on Linux (Git ignores mode changes for untracked output), and run `umask 000` inside the container so generated files remain removable from the host:

```bash
chmod -R a+rwX .
```

## Apple Silicon (`arm64`)

The `sbt` image runs natively on `arm64` machines. The Maven and Gradle images are published for `linux/amd64` only: add `--platform linux/amd64` to `docker run`. Emulation then makes compilation and the first run noticeably slower.

## Run Default HTTP `Debug`

```bash
docker compose up -d --wait
chmod -R a+rwX .
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://httpbin:8080 "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug" && galaxio report gatling'
```

## Run All Protocols (`all` and `kafka-avro`)

The `runner` service is on the stand's Compose network, so pass the internal service hostnames instead of `localhost` (and `kafka:19092` instead of `localhost:9092`):

```bash
docker compose --profile all up -d --wait
chmod -R a+rwX .
docker compose run --rm runner \
  'umask 000 && sbt -batch -DschemaRegistryUrl=http://schema-registry:8081 "Compile / schemaRegistryRegister" "Compile / schemaRegistryDownload" && sbt -batch -Dprotocols=all,kafka-avro -DbaseUrl=http://httpbin:8080 -DdbUrl=jdbc:postgresql://postgres:5432/postgres -DkafkaUrl=kafka:19092 -DschemaRegistryUrl=http://schema-registry:8081 -DamqpHost=rabbitmq "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug" && galaxio report gatling -o stats --overwrite'
```

To run without Avro, omit the register/download command and pass `-Dprotocols=all`.

## First-Run Download Note

Because the container starts cleanly with `--rm` and this repository pins `sbt 1.12.15` and `gatling-sbt 4.19.1`, the first run downloads those artifacts and plugin dependencies from Maven Central and `https://packages.confluent.io/maven/`. Plan extra time and ensure outbound HTTPS access is available on the first run.
