@file:Suppress("DEPRECATION")

package org.galaxio.performance.demo.orders

import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpProtocolBuilder
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.producer.ProducerConfig
import org.galaxio.gatling.amqp.javaapi.AmqpDsl.amqp
import org.galaxio.gatling.amqp.javaapi.AmqpDsl.rabbitmq
import org.galaxio.gatling.amqp.javaapi.protocol.AmqpProtocolBuilder
import org.galaxio.gatling.amqp.javaapi.protocol.AmqpQueue
import org.galaxio.gatling.javaapi.JdbcDsl.DB
import org.galaxio.gatling.javaapi.SimulationConfig.baseUrl
import org.galaxio.gatling.javaapi.SimulationConfig.getIntParam
import org.galaxio.gatling.javaapi.SimulationConfig.getStringParam
import org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilder
import org.galaxio.gatling.kafka.javaapi.KafkaDsl.kafka
import org.galaxio.gatling.kafka.javaapi.protocol.KafkaProtocolBuilder
import java.time.Duration

/**
 * Connections to the systems of the stand. Every parameter is read by Picatinny's `SimulationConfig` from
 * `simulation.conf`, and a JVM property such as `-DbaseUrl=...` replaces the default.
 */
object Protocols {

    val kafkaTopic: String = getStringParam("kafkaTopic")
    val amqpQueue: String = getStringParam("amqpQueue")

    val httpProtocol: HttpProtocolBuilder = http
        .baseUrl(baseUrl())
        .acceptHeader("application/json")
        .contentTypeHeader("application/json")

    val jdbcProtocol: JdbcProtocolBuilder = DB()
        .url(getStringParam("dbUrl"))
        .username(getStringParam("dbUser"))
        .password(getStringParam("dbPassword"))
        .protocolBuilder()

    /** `auto.offset.reset=latest` shows a run only the messages sent during it, not those of earlier runs. */
    val kafkaProtocol: KafkaProtocolBuilder = kafka()
        .producerSettings(
            mapOf<String, Any>(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG to getStringParam("kafkaUrl"),
                ProducerConfig.ACKS_CONFIG to "1",
            ),
        )
        .consumeSettings(
            mapOf<String, Any>(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG to getStringParam("kafkaUrl"),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG to "latest",
            ),
        )
        .timeout(Duration.ofSeconds(10))

    /**
     * The plugin declares the queue before the first message. A reply that does not come within `replyTimeout`
     * milliseconds is a failed request.
     */
    val amqpProtocol: AmqpProtocolBuilder = amqp()
        .connectionFactory(
            rabbitmq()
                .host(getStringParam("amqpHost"))
                .port(getIntParam("amqpPort"))
                .username(getStringParam("amqpLogin"))
                .password(getStringParam("amqpPassword"))
                .vhost("/")
                .build(),
        )
        .replyTimeout(10_000L)
        .consumerThreadsCount(1)
        .usePersistentDeliveryMode()
        .declare(AmqpQueue(amqpQueue, true, false, false, mapOf<String, Any>()))
}
