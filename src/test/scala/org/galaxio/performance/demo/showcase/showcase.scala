package org.galaxio.performance.demo

import io.gatling.core.Predef._
import io.gatling.core.protocol.Protocol
import io.gatling.core.structure.{PopulationBuilder, ScenarioBuilder}
import io.gatling.http.Predef._
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.producer.ProducerConfig
import org.galaxio.gatling.amqp.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.gatling.utils.IntensityConverter.getIntensityFromString
import org.galaxio.performance.demo.showcase.scenarios._

import java.net.URI
import java.nio.file.{Files, Paths}
import scala.concurrent.duration.{DurationInt, FiniteDuration}

package object showcase {

  // All parameters are loaded through Picatinny's SimulationConfig so every default in simulation.conf
  // can be overridden at runtime with JVM -D properties without editing source files.
  val pacing: FiniteDuration    = getDurationParam("pacing")
  val scenarioName: String      = getStringParam("scenarioName")
  val protocolsParam: String    = getStringParam("protocols")
  val dbUrl: String             = getStringParam("dbUrl")
  val dbUser: String            = getStringParam("dbUser")
  val dbPassword: String        = getStringParam("dbPassword")
  val kafkaUrl: String          = getStringParam("kafkaUrl")
  val kafkaTopic: String        = getStringParam("kafkaTopic")
  val kafkaAvroTopic: String    = "myTopic.avro"
  val schemaRegistryUrl: String = getStringParam("schemaRegistryUrl")
  val orderSchema: String       = getStringParam("orderSchema")
  val amqpHost: String          = getStringParam("amqpHost")
  val amqpPort: Int             = getIntParam("amqpPort")
  val amqpLogin: String         = getStringParam("amqpLogin")
  val amqpPassword: String      = getStringParam("amqpPassword")
  val amqpQueue: String         = getStringParam("amqpQueue")
  val redisHost: String         = getStringParam("redisHost")
  val redisPort: Int            = getIntParam("redisPort")
  val picatinnyStand: Boolean   = getBooleanParam("picatinnyStand")
  val invoiceUrl: String        = getStringParam("invoiceUrl")
  val vaultUrl: String          = getStringParam("vaultUrl")
  val vaultRoleId: String       = getStringParam("vaultRoleId")
  val vaultSecretId: String     = getStringParam("vaultSecretId")
  val jwtSecret: String         = getStringParam("jwtSecret")
  val sessionStore: String      = getStringParam("sessionStore")
  val checkoutIntensity: Double = getIntensityFromString(getStringParam("checkoutIntensity"))

  /** Host of `baseUrl`: `http://localhost:8080` gives `localhost`. Gatling's own `addCookie` takes it from `baseUrl`, but
    * Picatinny's `restoreCookies` has no default and asks for the cookie domain.
    */
  lazy val baseHost: String = URI.create(baseUrl).getHost

  final case class ProtocolEntry(
      name: String,
      checkRequest: String,
      protocol: () => Protocol,
      scenario: () => ScenarioBuilder,
      setupScenario: Option[() => ScenarioBuilder] = None,
      preflight: () => Unit = () => (),
  ) {
    def debugPopulation(): PopulationBuilder = {
      val p = protocol()
      setupScenario match {
        case Some(setup) =>
          setup().inject(atOnceUsers(1)).protocols(p).andThen(scenario().inject(atOnceUsers(1)).protocols(p))
        case None        =>
          scenario().inject(atOnceUsers(1)).protocols(p)
      }
    }

    def loadPopulation(injector: Seq[io.gatling.core.controller.inject.open.OpenInjectionStep]): PopulationBuilder = {
      val p = protocol()
      setupScenario match {
        case Some(setup) =>
          setup().inject(atOnceUsers(1)).protocols(p).andThen(scenario().inject(injector).protocols(p))
        case None        =>
          scenario().inject(injector).protocols(p)
      }
    }
  }

  lazy val httpProtocol: Protocol = http
    .baseUrl(baseUrl)
    .acceptHeader("application/json, text/html;q=0.9,*/*;q=0.8")
    .contentTypeHeader("application/json")
    .userAgentHeader("galaxio-gatling-demo")
    .disableFollowRedirect

  // Calling .protocolBuilder converts the connection settings step cleanly to Protocol in Scala.
  @scala.annotation.nowarn("cat=deprecation")
  lazy val jdbcProtocol: Protocol = DB
    .url(dbUrl)
    .username(dbUser)
    .password(dbPassword)
    .connectionTimeout(10.seconds)
    .protocolBuilder

  // auto.offset.reset=latest ensures each request-reply consumer sees only new messages from the current run,
  // preventing stale messages from previous runs on the same broker from interfering.
  @scala.annotation.nowarn("cat=deprecation")
  lazy val kafkaProtocol: Protocol = kafka
    .producerSettings(
      Map(
        ProducerConfig.ACKS_CONFIG              -> "1",
        ProducerConfig.BOOTSTRAP_SERVERS_CONFIG -> kafkaUrl,
      ),
    )
    .consumeSettings(
      Map(
        ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG -> kafkaUrl,
        ConsumerConfig.AUTO_OFFSET_RESET_CONFIG -> "latest",
      ),
    )
    .timeout(10.seconds)

  @scala.annotation.nowarn("cat=deprecation")
  lazy val kafkaAvroProtocol: Protocol = kafka
    .producerSettings(
      Map(
        ProducerConfig.ACKS_CONFIG              -> "1",
        ProducerConfig.BOOTSTRAP_SERVERS_CONFIG -> kafkaUrl,
      ),
    )
    .consumeSettings(
      Map(
        ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG -> kafkaUrl,
        ConsumerConfig.AUTO_OFFSET_RESET_CONFIG -> "latest",
      ),
    )
    .timeout(10.seconds)

  // The queue is declared with autoDelete=false (the plugin default is true) so it survives between runs.
  // replyTimeout bounds request-reply waiting so a missing response fails fast instead of hanging.
  @scala.annotation.nowarn("cat=deprecation")
  lazy val amqpProtocol: Protocol = amqp
    .connectionFactory(
      rabbitmq
        .host(amqpHost)
        .port(amqpPort)
        .username(amqpLogin)
        .password(amqpPassword)
        .vhost("/"),
    )
    .replyTimeout(10000)
    .consumerThreadsCount(1)
    .usePersistentDeliveryMode
    .declare(queue(amqpQueue, durable = true, exclusive = false, autoDelete = false))

  private val protocolCatalog: Map[String, ProtocolEntry] = Map(
    "http"       -> ProtocolEntry(
      name = "http",
      checkRequest = "POST /anything/orders/preview",
      protocol = () => httpProtocol,
      scenario = () => HttpScenario(),
    ),
    "jdbc"       -> ProtocolEntry(
      name = "jdbc",
      checkRequest = "JDBC SELECT order",
      protocol = () => jdbcProtocol,
      scenario = () => JdbcScenario(),
      setupScenario = Some(() => JdbcScenario.setup()),
    ),
    "kafka"      -> ProtocolEntry(
      name = "kafka",
      checkRequest = "Kafka order round trip",
      protocol = () => kafkaProtocol,
      scenario = () => KafkaScenario(),
    ),
    "kafka-avro" -> ProtocolEntry(
      name = "kafka-avro",
      checkRequest = "Kafka Avro order round trip",
      protocol = () => kafkaAvroProtocol,
      scenario = () => KafkaAvroScenario(),
      // Fail early with actionable sbt instructions if the Avro schema has not been downloaded yet.
      preflight = () => {
        val path = Paths.get(orderSchema)
        if (!Files.exists(path)) {
          throw new IllegalStateException(
            s"Downloaded Avro schema not found at $orderSchema. Run: " +
              "(cd schema-registry-sbt2 && sbt schemaRegistryRegister schemaRegistryDownload)",
          )
        }
      },
    ),
    "amqp"       -> ProtocolEntry(
      name = "amqp",
      checkRequest = "AMQP order round trip",
      protocol = () => amqpProtocol,
      scenario = () => AmqpScenario(),
    ),
  )

  // `kafka-avro` stays outside `all` because it requires registering and downloading the schema first.
  private val allProtocols: Seq[String] = Seq("http", "jdbc", "kafka", "amqp")
  private val allowedNames: Seq[String] = Seq("http", "jdbc", "kafka", "kafka-avro", "amqp", "all")

  // Parses -Dprotocols, expands `all`, removes duplicates (so `http,http` injects one user, not two),
  // and rejects empty or unknown values with the list of valid names.
  def selectedProtocols: Seq[ProtocolEntry] = {
    val rawTokens = protocolsParam.split(",").toSeq.map(_.trim).filter(_.nonEmpty)
    if (rawTokens.isEmpty) {
      throw new IllegalArgumentException(
        s"Property -Dprotocols must not be empty. Allowed values: ${allowedNames.mkString(", ")}",
      )
    }
    val expanded  = rawTokens.flatMap {
      case "all"                                    => allProtocols
      case known if protocolCatalog.contains(known) => Seq(known)
      case unknown                                  =>
        throw new IllegalArgumentException(
          s"Unknown protocol '$unknown' in -Dprotocols='$protocolsParam'. Allowed values: ${allowedNames.mkString(", ")}",
        )
    }.distinct
    val entries   = expanded.map(protocolCatalog)
    entries.foreach(_.preflight())
    entries
  }
}
