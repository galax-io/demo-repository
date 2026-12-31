# Documentation

This handbook follows the [Diátaxis](https://diataxis.fr/) structure: tutorials, how-to guides, reference, and explanation.

## Tutorials

There are two routes. Pick one by what you want to test.

### Your Own Project

You create a project with `galaxio` and need only Docker. Start with the first lesson; the others continue from it.

- [Create a Project and Get Your First Report](tutorials/first-report.md) — create a project with `galaxio`, run it in the runtime image, and learn to read the numbers of its report.
- [Make Your Team's Own Template](tutorials/own-template.md) — turn your project into a template, and create the project of the next service with one command.
- [Turn an OpenAPI Description into a Load Test](tutorials/openapi.md) — generate a project from an OpenAPI file, connect its requests, and follow a change of the API.
- [Turn a Postman Collection into a Load Test](tutorials/postman.md) — generate a project from a collection with one command, connect its requests, and run it.
- [Add a Browser Recording to a Load Test](tutorials/har.md) — take requests from a HAR file, and keep its tokens out of the repository.
- [Run a Load Test in GitHub Actions](tutorials/ci.md) — run the test on every push, read the report on the page of the run, and see a missed requirement stop it.
- [Add a Scenario with an AI Agent](tutorials/agent.md) — let an agent with the plugin `galaxio-gatling` add a PostgreSQL scenario, and review its work.

### Protocols and Techniques on the Demo Project

You write simulations in this repository, next to its local systems. Start with the setup.

- [Set Up the Demo Project](tutorials/setup.md) — get the project, start the systems, and compile; the lessons of this route begin here.
- [Load-Test PostgreSQL with `gatling-jdbc-plugin`](tutorials/jdbc.md) — write a load test that inserts orders and checks the rows it reads back.
- [Load-Test Kafka with `gatling-kafka-plugin`](tutorials/kafka.md) — write a load test that sends orders and checks the replies.
- [Load-Test RabbitMQ with `gatling-amqp-plugin`](tutorials/amqp.md) — write a load test that publishes orders and checks the replies.
- [Simulate a Realistic Checkout with `gatling-picatinny`](tutorials/checkout.md) — mix browsing visitors with customers who sign in, order, and pay.
- [Set Requirements and Get a Verdict](tutorials/requirements.md) — write the requirements in an OpenNFR file and let the test pass or fail by them, and find out why it failed.
- [Find the Maximum and Confirm Stability](tutorials/limit.md) — find the maximum by the metrics of each step, confirm it with an OpenNFR gate, and check the stability.

## How-to Guides

- [Upgrade a Project](how-to/upgrade-project.md) — move your own load test to a tested set of versions and compare the runs.
- [Run a Load Test in CI](how-to/run-in-ci.md) — run your own test in GitHub Actions or GitLab CI, with parameters, secrets, and a report.
- [Verify a Galaxio Image and Pin It in CI](how-to/verify-images.md) — check who built the image with `cosign` and pin its digest in the pipeline.
- [Override Parameters at Runtime](how-to/override-parameters.md) — change target URLs, protocols, and load shape with JVM `-D` flags.
- [How to Load-Test Typical Database Operations](how-to/jdbc-operations.md) — transactions, checks, large answers, procedures, pool and timeouts with `gatling-jdbc-plugin`.
- [How to Match Kafka Replies to Requests](how-to/kafka-replies.md) — by key, by value, or by a header, and sending without a reply, with `gatling-kafka-plugin`.
- [How to Send Avro Messages with a Schema Registry](how-to/kafka-avro.md) — as a record or as a case class, with the schema from the registry.
- [Register, Download, and Evolve Avro Schemas](how-to/avro-schema-registry.md) — use `sbt-schema-registry-plugin` with the local Schema Registry and run `kafka-avro`.
- [How to Load-Test from Java or Kotlin](how-to/java-kotlin.md) — run the order scenario in Java with Maven or Kotlin with Gradle, and make it your own project.
- [Run in the Runtime Image](how-to/run-in-runtime-image.md) — run Gatling and `galaxio report gatling` inside the Galaxio runtime image.
- [The Canary](how-to/canary.md) — what the `canary` workflow verifies, how to run it locally, and how a new image tag arrives.
- [Read Simulation Results](how-to/read-results.md) — inspect Gatling HTML reports and `galaxio report gatling`, understand percentile differences, and check verdicts.
- [Troubleshoot the Local Stand](how-to/troubleshoot.md) — fix occupied ports, UID `65532` permissions, `arm64` emulation, and first-run downloads.

## Reference

- [Project Layout](reference/project-layout.md) — files, packages, and where each responsibility lives.
- [Versions Tested Together](reference/versions.md) — the set of Gatling, plugins, and images that passes the checks, and the sets of the releases.
- [Configuration](reference/configuration.md) — `simulation.conf`, `gatling.conf`, `logback.xml`, and load profiles.
- [Feeders](reference/feeders.md) — CSV search queries, Picatinny `GeneratedFeeder` / `Faker`, and data from HTTP, the environment, and Vault.
- [Checks](reference/checks.md) — response and delivery verification across all protocols.
- [Assertions](reference/assertions.md) — `Debug` pass/fail contract and exit codes.
- [HTTP Protocol](reference/http.md) — `go-httpbin` target, headers, and echoed payload checks.
- [JDBC Protocol](reference/jdbc.md) — PostgreSQL setup, `insertInto`, and parameterized `queryP`.
- [Kafka Protocol](reference/kafka.md) — KRaft broker listeners, `requestReply`, and plain JSON round trips.
- [AMQP Protocol](reference/amqp.md) — RabbitMQ durable queue declaration and `requestReply`.
- [Picatinny Integration](reference/picatinny.md) — every group of Picatinny features and the file that shows it.

## Explanation

- [Relationship to `templates-gatling`](explanation/templates-gatling.md) — pinned baseline `scala-sbt` (`f1bb53c`) and intentional divergences `D-1` through `D-15`.
- [Focusing Comments on Galaxio Features](explanation/teaching-comments.md) — why comments explain user-facing Galaxio features rather than every Gatling action.
- [Anti-Patterns and What to Do Instead](explanation/anti-patterns.md) — common Gatling and multi-protocol mistakes avoided in this stand.
