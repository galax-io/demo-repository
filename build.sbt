import Dependencies._

enablePlugins(GatlingPlugin)

lazy val root = (project in file("."))
  .settings(
    inThisBuild(
      List(
        organization := "org.galaxio.performance.demo",
        scalaVersion := "2.13.18",
        version      := "0.1.0",
      ),
    ),
    name                  := "demo-repository",
    resolvers ++= Seq(
      "Confluent" at "https://packages.confluent.io/maven/",
    ),
    libraryDependencies ++= gatling,
    libraryDependencies ++= gatlingPicatinny,
    libraryDependencies ++= gatlingJdbc,
    libraryDependencies ++= gatlingKafka,
    libraryDependencies ++= confluentAvro,
    libraryDependencies ++= gatlingAmqp,
    libraryDependencies ++= janino,
    scalacOptions ++= Seq(
      "-encoding",
      "UTF-8",
      "-Xfatal-warnings",
      "-deprecation",
      "-feature",
      "-unchecked",
      "-language:implicitConversions",
      "-language:higherKinds",
      "-language:existentials",
      "-language:postfixOps",
    ),
    // sbt 2 nests build outputs under target/out/jvm/...; keeping Gatling reports at target/gatling
    // preserves the path expected by galaxio report gatling and CI workflows.
    Gatling / target      := baseDirectory.value / "target" / "gatling",
    // sbt 2 caches tasks on disk by default; without Def.uncached, Gatling / javaOptions freezes across runs and drops -D overrides.
    Gatling / javaOptions := Def.uncached(overrideDefaultJavaOptions()),
  )

// The same JVM property as the simulations read, so one build serves the host and the Compose network.
schemaRegistryUrls := Seq(sys.props.getOrElse("schemaRegistryUrl", "http://localhost:8081"))

// Maps a local Avro file to its subject for `schemaRegistryRegister`. Registering the same text again gives the same version.
schemaRegistryRegistrations := Seq(
  SchemaRegistration("myTopic.avro-value", baseDirectory.value / "src/test/resources/avro/order.avsc"),
)

// An exact version, so a run is reproducible: it is read from the registry once and kept by its file afterwards.
schemaRegistrySubjects := Seq(RegistrySubject.pinned("myTopic.avro-value", 1))

// Keep downloaded schemas directly under target/schemas so simulation.conf's orderSchema path stays stable under sbt 2.
schemaRegistryTargetFolder := baseDirectory.value / "target" / "schemas"
