# Code of the How-to Guides

Each directory holds the files of one guide, under the same paths as in the project:

| Directory | Guide |
| --- | --- |
| [`jdbc-operations`](jdbc-operations) | [How to Load-Test Typical Database Operations](../../docs/how-to/jdbc-operations.md) |
| [`kafka-replies`](kafka-replies) | [How to Match Kafka Replies to Requests](../../docs/how-to/kafka-replies.md) |
| [`kafka-avro`](kafka-avro) | [How to Send Avro Messages with a Schema Registry](../../docs/how-to/kafka-avro.md) |

To run one without typing it, copy its files into the project from the root of the repository, and then use the commands of the guide:

```bash
cp -R examples/how-to/jdbc-operations/src .
```
