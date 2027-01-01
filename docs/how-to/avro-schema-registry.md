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

Version 2 of the plugin runs on `sbt` 2, and the simulations run on `sbt` 1. So `schema-registry-sbt2/` is a small `sbt` 2 project of its own: it registers `order.avsc` under `myTopic.avro-value`, pins version `1` for the download, and writes the file into `target/schemas/` of the demo project. The address of the registry can be changed with `-DschemaRegistryUrl`.

Source: [schema-registry-sbt2/build.sbt](../../schema-registry-sbt2/build.sbt)

```scala
// The same JVM property as the simulations read, so one build serves the host and the Compose network.
schemaRegistryUrls := Seq(sys.props.getOrElse("schemaRegistryUrl", "http://localhost:8081"))

// Maps a local Avro file to its subject for `schemaRegistryRegister`. Registering the same text again gives the same version.
schemaRegistryRegistrations := Seq(
  SchemaRegistration("myTopic.avro-value", baseDirectory.value.getParentFile / "src/test/resources/avro/order.avsc"),
)

// An exact version, so a run is reproducible: it is read from the registry once and kept by its file afterwards.
schemaRegistrySubjects := Seq(RegistrySubject.pinned("myTopic.avro-value", 1))

// The default is a folder under this project's target. The simulations read the one of the repository.
schemaRegistryTargetFolder := baseDirectory.value.getParentFile / "target" / "schemas"
```

`auto.register.schemas` is set to `false` in `KafkaAvroActions.scala`, so the simulation relies strictly on the schema registered and downloaded by the sbt plugin.

## Register, Download, and Run `kafka-avro`

```bash
docker compose --profile kafka up -d --wait
(cd schema-registry-sbt2 && sbt schemaRegistryRegister schemaRegistryDownload)
sbt -Dprotocols=kafka-avro "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
```

Inside the Compose network (runtime image), add `-DschemaRegistryUrl=http://schema-registry:8081` to both `sbt` commands, and `-DkafkaUrl=kafka:19092` to the simulation.

If `target/schemas/myTopic.avro-value-1.avsc` does not exist when `-Dprotocols=kafka-avro` is selected, the simulation fails immediately and prints the command above.

Run the tasks of the next sections in `schema-registry-sbt2/`.

## Check That a New Schema Breaks Nobody

A registry checks a new schema by the compatibility level of the subject. The default, `BACKWARD`, only asks whether readers of the new schema can read old messages. It lets you remove `sku`, and consumers that still use the old schema then cannot read new messages. To protect them too, give the subject the level `FULL` in the build of `schema-registry-sbt2/`:

```scala
schemaRegistryCompatibility := Map("myTopic.avro-value" -> CompatibilityLevel.Full)
```

Write it to the registry. With a registry that other teams use, agree on the level with its owner first.

```bash
sbt schemaRegistrySetCompatibility
```

Then, before you register a changed `order.avsc`, ask the registry:

```bash
sbt schemaRegistryTestCompatibility
```

The task fails when the change breaks the level, and the log says why. With `FULL`, removing `sku` fails, and so does changing `quantity` from `int` to `string`. A new field with a default value passes. Run the task on every pull request that changes a schema. It compares with the latest version only; to compare with every version, use `CompatibilityLevel.FullTransitive`.

## Evolve the Schema on a Running Stand

When you add a backward-compatible field (for example, a field with a default value) to `src/test/resources/avro/order.avsc` on a running stand:

1. Run `sbt schemaRegistryRegister`. Schema Registry assigns version `2` to `myTopic.avro-value`.
2. Change the pinned version to `RegistrySubject.pinned("myTopic.avro-value", 2)` in the build of `schema-registry-sbt2/`, and `orderSchema` in `src/test/resources/simulation.conf` (or pass `-DorderSchema=target/schemas/myTopic.avro-value-2.avsc` to the simulation).
3. Run `sbt schemaRegistryDownload` to fetch `target/schemas/myTopic.avro-value-2.avsc`.
4. To reset back to version `1`, recreate the stand with `docker compose --profile kafka down -v` and start again.

## Inspect Registered Subjects

```bash
curl -sS http://localhost:8081/subjects
curl -sS http://localhost:8081/subjects/myTopic.avro-value/versions
```

The plugin lists them too, with their compatibility levels: `sbt schemaRegistryListSubjects`. To delete a subject, and for the other tasks, see [How to Look After a Registry](https://github.com/galax-io/sbt-schema-registry-plugin/blob/main/docs/how-to/manage-registry.md).
