import Dependencies._
import org.galaxio.avro.{RegistryRegistration, RegistrySubject}

enablePlugins(GatlingPlugin)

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
    schemaRegistryUrl           := schemaRegistryEndpoint,
    schemaRegistryTargetFolder  := (Compile / target).value / "schemas",
    schemaRegistryRegistrations := Seq(
      RegistryRegistration(
        "myTopic.avro-value",
        baseDirectory.value / "src/test/resources/avro/order.avsc",
      ),
    ),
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
