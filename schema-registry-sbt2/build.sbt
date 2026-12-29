// sbt-schema-registry-plugin 2.x runs on sbt 2 only, and the simulations of this repository run on sbt 1. This project
// downloads the schema with 2.x into the folder they read: see orderSchema in ../src/test/resources/simulation.conf.
// Register the schema first, as the README says: 2.x only downloads.

// The Scala of the sbt of project/build.properties. Nothing is compiled here, but sbt asks for it.
scalaVersion := "3.9.0"

// The same JVM property as the build of the repository reads, for the host and for the Compose network.
schemaRegistryUrls := Seq(sys.props.getOrElse("schemaRegistryUrl", "http://localhost:8081"))

// An exact version, so a run is reproducible: it is read from the registry once and kept by its file afterwards.
schemaRegistrySubjects := Seq(RegistrySubject.pinned("myTopic.avro-value", 1))

// The default is a folder under this project's target. The simulations read the one of the repository.
schemaRegistryTargetFolder := baseDirectory.value.getParentFile / "target" / "schemas"
