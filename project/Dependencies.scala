import sbt._

object Dependencies {
  lazy val gatling: Seq[ModuleID] = Seq(
    "io.gatling.highcharts" % "gatling-charts-highcharts",
    "io.gatling"            % "gatling-test-framework",
  ).map(_ % "3.13.5" % Test)

  // Picatinny supplies SimulationConfig, Faker/GeneratedFeeder, and the startup load banner.
  lazy val gatlingPicatinny: Seq[ModuleID] = Seq("org.galaxio" %% "gatling-picatinny" % "1.31.0")

  // gatling-jdbc-plugin does not bundle vendor drivers, so PostgreSQL is declared explicitly alongside it.
  lazy val gatlingJdbc: Seq[ModuleID] = Seq(
    "org.galaxio"   %% "gatling-jdbc-plugin" % "1.8.0"   % Test,
    "org.postgresql" % "postgresql"          % "42.7.13" % Test,
  )

  // kafka-streams is intentionally omitted: these request-reply scenarios do not run a streams topology.
  lazy val gatlingKafka: Seq[ModuleID] = Seq(
    "org.galaxio" %% "gatling-kafka-plugin" % "2.2.0" % Test,
  )

  // Confluent Avro serializers are optional for plain Kafka and excluded from transitive kafka-clients
  // so they always share the exact kafka-clients version brought by gatling-kafka-plugin.
  lazy val confluentAvro: Seq[ModuleID] = Seq(
    "io.confluent" % "kafka-avro-serializer"    % "7.9.10" % Test,
    "io.confluent" % "kafka-streams-avro-serde" % "7.9.12" % Test,
  ).map(_.exclude("org.apache.kafka", "kafka-clients"))

  // Temporary: remove the exclusion with gatling-amqp-plugin 1.4.1. The amqp-client of 1.4.0 replaces the Netty of
  // Gatling, and the first HTTPS request ends the run with NoSuchMethodError.
  lazy val gatlingAmqp: Seq[ModuleID] = Seq(
    ("org.galaxio" %% "gatling-amqp-plugin" % "1.4.0" % Test).excludeAll(ExclusionRule("io.netty")),
  )

  lazy val janino: Seq[ModuleID] = Seq("org.codehaus.janino" % "janino" % "3.1.12")
}
