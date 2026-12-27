# Versions Tested Together

From `v0.4.0` on, every release of this repository is a set of versions that passed its checks together: all simulations against the local stand and the projects in Java and Kotlin. This page names the set. Take all versions from one set: a library built for another line of Gatling compiles and fails at run time.

<!-- versions: begin -->

| Galaxio | What it is |
| --- | --- |
| `gatling-picatinny` `1.31.0` | feeders, configuration, transactions, load profiles, requirements |
| `gatling-jdbc-plugin` `1.8.0` | databases |
| `gatling-kafka-plugin` `2.2.0` | Kafka |
| `gatling-amqp-plugin` `1.4.0` | RabbitMQ |
| `sbt-schema-registry-plugin` `1.12.0` | Avro schemas in an `sbt` build |
| `galaxioteam/gatling-sbt-runtime:17-0.11.0` | image that runs an `sbt` project |
| `galaxioteam/gatling-maven-runtime:17-0.11.0` | image that runs a Maven project |
| `galaxioteam/gatling-gradle-runtime:17-0.11.0` | image that runs a Gradle project |

| Gatling and build tools | What it is |
| --- | --- |
| Gatling `3.13.5` | the load-testing tool |
| `gatling-sbt` `4.19.1` | Gatling in an `sbt` build |
| `gatling-maven-plugin` `4.21.10` | Gatling in a Maven build |
| `io.gatling.gradle` `3.13.5.4` | Gatling in a Gradle build |
| `sbt` `1.12.15`, Scala `2.13.18` | the build of this project |

<!-- versions: end -->

All of them need Java 17. The databases and brokers of the stand, with their versions, are in [`docker-compose.yml`](../../docker-compose.yml).

Version 1.4.0 of `gatling-amqp-plugin` needs one more line in the build: without the exclusion of `io.netty` the first HTTPS request ends the run. See `gatlingAmqp` in [`project/Dependencies.scala`](../../project/Dependencies.scala), and the same in [Maven](../../examples/java-maven/pom.xml) and [Gradle](../../examples/kotlin-gradle/build.gradle.kts).

## The Set of a Release

On `main` this page shows what is tested now, which can be ahead of the last release. For the set of a release, choose its tag on GitHub, or read the build files of the tag:

```bash
git show v0.4.0:project/Dependencies.scala
```

| Release | Gatling | `gatling-sbt` | Picatinny | JDBC | Kafka | AMQP |
| --- | --- | --- | --- | --- | --- | --- |
| [`v0.4.0`](https://github.com/galax-io/demo-repository/releases/tag/v0.4.0) | 3.13.5 | 4.19.1 | 1.31.0 | 1.8.0 | 2.2.0 | 1.4.0 |
| [`v0.3.0`](https://github.com/galax-io/demo-repository/releases/tag/v0.3.0) | 3.11.5 | 4.18.4 | 1.10.4 | — | — | — |

Releases before `v0.3.0` have the same versions as `v0.3.0`. Releases after `v0.4.0` carry this page.

To move a project to a set, see [Upgrade a Project](../how-to/upgrade-project.md). To try it on a ready example, follow the tutorial [Upgrade a Project to a Tested Set of Versions](../tutorials/upgrade.md).
