# Contributing to demo-repository

Thank you for contributing to this Gatling multi-protocol demo stand and reference guide.

## Prerequisites

- Docker with Compose v2 (`docker compose`)
- JDK 17 (only needed if running `sbt` on the host instead of the `runner` service)
- sbt (the pinned version is read from `project/build.properties`)
- `galaxio` CLI (`0.21.0` or newer; preinstalled in the runtime image)
- Optional local hook tools: `lefthook`, `shfmt`

## Install Git Hooks

Run once per clone:

```bash
scripts/install-hooks.sh
```

The hooks run formatting checks (`lefthook.yml`) and enforce Conventional Commits.

## Start the Local Stand

Base HTTP target only:

```bash
docker compose up -d --wait
```

All protocol targets (`httpbin`, PostgreSQL, Apache Kafka, Confluent Schema Registry, RabbitMQ, Redis, WireMock):

```bash
docker compose --profile all up -d --wait
```

Stop and remove containers:

```bash
docker compose --profile all down -v
```

## Verification Commands

Run before opening a pull request:

```bash
sbt -batch scalafmtCheckAll scalafmtSbtCheck Test/compile
bash scripts/check-rules.sh
bash scripts/check-speckit.sh
rc=0; for t in scripts/*_test.sh .githooks/*_test.sh; do bash "$t" || rc=1; done; [ "$rc" = 0 ]
```

If you change scenarios, feeders, simulations, configuration, or Compose services, run the affected simulations against the running stand:

```bash
sbt -batch "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
sbt -batch "Compile / schemaRegistryRegister" "Compile / schemaRegistryDownload"
sbt -batch -Dprotocols=all,kafka-avro "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
sbt -batch -DpicatinnyStand=true "Gatling/testOnly org.galaxio.performance.demo.showcase.MixedLoad"
galaxio report gatling
```

If you change a tutorial that the `new-project` workflow follows, run its commands from the page and compare the output:

```bash
bash scripts/tutorial.sh docs/tutorials/first-report.md
```

If you change a `runner` service, also create and run a new project with the `galaxio` on your `PATH`:

```bash
bash scripts/new-project.sh scala-sbt     # or scala-gradle, java-maven, java-gradle, kotlin-maven, kotlin-gradle
```

For load-shape changes (`Stability`, `MaxPerformance`, or injection parameters), also run `Stability` and verify the Picatinny load banner prints in the console.

## Proposing a Change

1. Open an issue in this repository describing the problem, expected behavior, or documentation gap.
2. Create a short-lived branch from `main`.
3. Keep commits small and follow Conventional Commits (`feat:`, `fix:`, `docs:`, `chore:`).
4. Do not add unit tests or internal plugin tests; keep checks as end-to-end Gatling scenarios against local containers.
5. Do not commit real credentials, unpinned image tags, or unpinned GitHub Action versions (pin every `uses:` to a 40-character commit SHA).
6. Open a pull request against `main` describing how you verified the change.

## Documentation Style

- This is an educational (teaching) project focused on Galaxio features: comment how each user-facing Galaxio feature works and why it is configured this way (Picatinny, protocol plugins, Schema Registry, `-Dprotocols`, runtime-container wiring). Do not comment every action or explain standard Gatling basics (`http`, `exec`, `status`, `jsonPath`, `csv`, `repeat`). Update comments in the same change as the code. See [docs/explanation/teaching-comments.md](docs/explanation/teaching-comments.md).
- Write `README.md`, `CONTRIBUTING.md`, and `docs/` in English.
- Organize `docs/` using Diátaxis (`tutorials/`, `how-to/`, `reference/`, `explanation/`).
- Every `scala`, `hocon`, and `yaml` code block in `docs/` must be a verbatim excerpt from a repository file preceded by a `Source:` line linking to that file.

## License

Contributions are licensed under the [Apache License 2.0](LICENSE).
