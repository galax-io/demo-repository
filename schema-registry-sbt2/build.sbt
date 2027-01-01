// sbt-schema-registry-plugin 2.x runs on sbt 2 only, and the simulations of this repository run on sbt 1. This project
// registers the schema of the stand and downloads it into the folder the simulations read: see orderSchema in
// ../src/test/resources/simulation.conf.

// The Scala of the sbt of project/build.properties. Nothing is compiled here, but sbt asks for it.
scalaVersion := "3.9.0"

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
