package org.galaxio.performance.demo.orders;

import io.gatling.javaapi.http.HttpProtocolBuilder;
import org.galaxio.gatling.javaapi.JdbcDsl;
import org.galaxio.gatling.kafka.javaapi.KafkaDsl;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.galaxio.gatling.amqp.javaapi.protocol.AmqpProtocolBuilder;
import org.galaxio.gatling.amqp.javaapi.protocol.AmqpQueue;
import org.galaxio.gatling.javaapi.protocol.JdbcProtocolBuilder;
import org.galaxio.gatling.kafka.javaapi.protocol.KafkaProtocolBuilder;

import java.time.Duration;
import java.util.Map;

import static io.gatling.javaapi.http.HttpDsl.http;
import static org.galaxio.gatling.amqp.javaapi.AmqpDsl.amqp;
import static org.galaxio.gatling.amqp.javaapi.AmqpDsl.rabbitmq;
import static org.galaxio.gatling.javaapi.SimulationConfig.baseUrl;
import static org.galaxio.gatling.javaapi.SimulationConfig.getIntParam;
import static org.galaxio.gatling.javaapi.SimulationConfig.getStringParam;

/**
 * Connections to the systems of the stand. Every parameter is read by Picatinny's {@code SimulationConfig} from
 * {@code simulation.conf}, and a JVM property such as {@code -DbaseUrl=...} replaces the default.
 */
@SuppressWarnings({"deprecation", "removal"})
public final class Protocols {

    public static final String KAFKA_TOPIC = getStringParam("kafkaTopic");
    public static final String AMQP_QUEUE = getStringParam("amqpQueue");

    public static final HttpProtocolBuilder HTTP = http
            .baseUrl(baseUrl())
            .acceptHeader("application/json")
            .contentTypeHeader("application/json");

    public static final JdbcProtocolBuilder JDBC = JdbcDsl.DB()
            .url(getStringParam("dbUrl"))
            .username(getStringParam("dbUser"))
            .password(getStringParam("dbPassword"))
            .protocolBuilder();

    /**
     * {@code auto.offset.reset=latest} shows a run only the messages sent during it, not those of earlier runs.
     */
    public static final KafkaProtocolBuilder KAFKA = KafkaDsl.kafka()
            .producerSettings(Map.of(
                    ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, getStringParam("kafkaUrl"),
                    ProducerConfig.ACKS_CONFIG, "1"))
            .consumeSettings(Map.of(
                    ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, getStringParam("kafkaUrl"),
                    ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "latest"))
            .timeout(Duration.ofSeconds(10));

    /**
     * The plugin declares the queue before the first message. A reply that does not come within {@code replyTimeout}
     * milliseconds is a failed request.
     */
    public static final AmqpProtocolBuilder AMQP = amqp()
            .connectionFactory(rabbitmq()
                    .host(getStringParam("amqpHost"))
                    .port(getIntParam("amqpPort"))
                    .username(getStringParam("amqpLogin"))
                    .password(getStringParam("amqpPassword"))
                    .vhost("/")
                    .build())
            .replyTimeout(10_000L)
            .consumerThreadsCount(1)
            .usePersistentDeliveryMode()
            .declare(new AmqpQueue(AMQP_QUEUE, true, false, false, Map.of()));

    private Protocols() {
    }
}
