# Code of the Tutorials

Each directory holds the files we have at the end of one lesson, under the same paths as in the project:

| Directory | Lesson |
| --- | --- |
| [`openapi`](openapi) | [Turn an OpenAPI Description into a Load Test](../../docs/tutorials/openapi.md); belongs to the project generated there |
| [`ci`](ci) | [Run a Load Test in GitHub Actions](../../docs/tutorials/ci.md); belongs to the project of the first lesson |
| [`jdbc`](jdbc) | [Load-Test PostgreSQL with `gatling-jdbc-plugin`](../../docs/tutorials/jdbc.md) |
| [`kafka`](kafka) | [Load-Test Kafka with `gatling-kafka-plugin`](../../docs/tutorials/kafka.md) |
| [`jdbc-transactions`](jdbc-transactions) | [Write to PostgreSQL in Transactions and Call a Procedure](../../docs/tutorials/jdbc-transactions.md), with the files of `jdbc` |
| [`kafka-avro`](kafka-avro) | [Load-Test Kafka with Avro and a Schema Registry](../../docs/tutorials/kafka-avro.md), with the files of `kafka` |
| [`amqp`](amqp) | [Load-Test RabbitMQ with `gatling-amqp-plugin`](../../docs/tutorials/amqp.md) |
| [`checkout`](checkout) | [Simulate a Realistic Checkout with `gatling-picatinny`](../../docs/tutorials/checkout.md) |
| [`requirements`](requirements) | [Set Requirements and Get a Verdict](../../docs/tutorials/requirements.md), with the files of `checkout` |
| [`read-report`](read-report) | [Read the Numbers of a Report](../../docs/tutorials/read-report.md) |
| [`upgrade`](upgrade) | [Upgrade a Project to a Tested Set of Versions](../../docs/tutorials/upgrade.md); belongs to the release `v0.3.0` of this repository |

To run any other lesson without typing it, copy its files into the project from the root of the repository, and then use the commands of the lesson:

```bash
cp -R examples/tutorials/kafka/src .
```
