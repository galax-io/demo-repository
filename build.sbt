import Dependencies._
import org.galaxio.avro.{RegistryRegistration, RegistrySubject}

// sbt-schema-registry-plugin registers SchemaDownloaderPlugin automatically (trigger = allRequirements).
enablePlugins(GatlingPlugin)

// Read schemaRegistryUrl from JVM -D properties so the same build registers and downloads schemas
// both from the host (http://localhost:8081) and from inside the Compose network (http://schema-registry:8081).
lazy val schemaRegistryEndpoint =
  sys.props.getOrElse("schemaRegistryUrl", "http://localhost:8081")

lazy val root = (project in file("."))
  .settings(
    inThisBuild(
      List(
        organization := "org.galaxio.performance.demo",
        scalaVersion := "2.13.18",
        version      := "0.1.0",
      ),
    ),
    name                        := "demo-repository",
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
  )
