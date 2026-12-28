# How-to: Register, Download, and Evolve Avro Schemas

This guide demonstrates the full `sbt-schema-registry-plugin` workflow against the local Confluent Schema Registry started by the `kafka` Compose profile.

## Schema Definition

The demo defines `DemoOrder` in `src/test/resources/avro/order.avsc`:

Source: [src/test/resources/avro/order.avsc](../../src/test/resources/avro/order.avsc)

```json
{
  "type": "record",
  "name": "DemoOrder",
  "namespace": "org.galaxio.performance.demo",
  "fields": [
    { "name": "orderId", "type": "string" },
    { "name": "sku", "type": "string" },
    { "name": "quantity", "type": "int" }
  ]
}
```

## sbt Configuration

`build.sbt` configures `schemaRegistryUrl` (overridable via `-DschemaRegistryUrl`), downloads schemas into `target/schemas/`, registers subject `myTopic.avro-value`, and pins download version `1`:

Source: [build.sbt](../../build.sbt)

```scala
    // Point sbt-schema-registry-plugin at the active registry and store downloaded .avsc files under target/
    // so generated artifacts never pollute src/ or git status.
    schemaRegistryUrl           := schemaRegistryEndpoint,
    schemaRegistryTargetFolder  := (Compile / target).value / "schemas",
    // Maps local Avro source files to Schema Registry subjects for `Compile / schemaRegistryRegister`.
    schemaRegistryRegistrations := Seq(
      RegistryRegistration(
        "myTopic.avro-value",
        baseDirectory.value / "src/test/resources/avro/order.avsc",
      ),
    ),
    // Pins the exact subject version fetched by `Compile / schemaRegistryDownload` for reproducible runs.
    schemaRegistrySubjects      := Seq(
      RegistrySubject("myTopic.avro-value", 1),
    ),
```

`auto.register.schemas` is set to `false` in `KafkaAvroActions.scala`, so the simulation relies strictly on the schema registered and downloaded by the sbt plugin.

## Register, Download, and Run `kafka-avro`

```bash
docker compose --profile kafka up -d --wait
sbt "Compile / schemaRegistryRegister" "Compile / schemaRegistryDownload"
sbt -Dprotocols=kafka-avro "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
```

Inside the Compose network (runtime image), add `-DkafkaUrl=kafka:19092 -DschemaRegistryUrl=http://schema-registry:8081` to both `sbt` commands.

If `target/schemas/myTopic.avro-value-1.avsc` does not exist when `-Dprotocols=kafka-avro` is selected, the simulation fails immediately and prints the two `sbt` tasks above.

## Check That a New Schema Breaks Nobody

A registry checks a new schema by the compatibility level of the subject. The default, `BACKWARD`, only asks whether readers of the new schema can read old messages. It lets you remove `sku`, and consumers that still use the old schema then cannot read new messages. To protect them too, set the level of the subject to `FULL`:

```bash
curl -sS -X PUT -H 'Content-Type: application/vnd.schemaregistry.v1+json' \
  --data '{"compatibility": "FULL"}' http://localhost:8081/config/myTopic.avro-value
```

With a registry that other teams use, agree on the level with its owner first. Then, before you register a changed `order.avsc`, ask the registry:

```bash
sbt "Compile / schemaRegistryTestCompatibility"
```

The task fails when the change breaks the level, and the log says why. With `FULL`, removing `sku` fails, and so does changing `quantity` from `int` to `string`. A new field with a default value passes. Run the task on every pull request that changes a schema. It compares with the latest version only; to compare with every version, use `FULL_TRANSITIVE`.

## Evolve the Schema on a Running Stand

When you add a backward-compatible field (for example, a field with a default value) to `src/test/resources/avro/order.avsc` on a running stand:

1. Run `sbt "Compile / schemaRegistryRegister"`. Schema Registry assigns version `2` to `myTopic.avro-value`.
2. Update `RegistrySubject("myTopic.avro-value", 2)` in `build.sbt` and `orderSchema` in `src/test/resources/simulation.conf` (or pass `-DorderSchema=target/schemas/myTopic.avro-value-2.avsc`).
3. Run `sbt "Compile / schemaRegistryDownload"` to fetch `target/schemas/myTopic.avro-value-2.avsc`.
4. To reset back to version `1`, recreate the stand with `docker compose --profile kafka down -v` and start again.

## Inspect Registered Subjects

```bash
curl -sS http://localhost:8081/subjects
curl -sS http://localhost:8081/subjects/myTopic.avro-value/versions
```
