package org.galaxio.performance.demo.orders.cases;

import io.gatling.javaapi.core.ChainBuilder;

import static io.gatling.javaapi.core.CoreDsl.exec;
import static io.gatling.javaapi.core.CoreDsl.jsonPath;
import static org.galaxio.gatling.kafka.javaapi.KafkaDsl.kafka;
import static org.galaxio.performance.demo.orders.Protocols.KAFKA_TOPIC;

public final class KafkaActions {

    /**
     * Sends the order and waits for it on the same topic, which proves the delivery without a service that answers. The
     * plugin finds the message of each virtual user by its key, the {@code orderId}.
     */
    public static final ChainBuilder orderRoundTrip = exec(
            kafka("Kafka order round trip")
                    .requestReply()
                    .requestTopic(KAFKA_TOPIC)
                    .replyTopic(KAFKA_TOPIC)
                    .send("#{orderId}", OrderPayload.ORDER)
                    .check(
                            jsonPath("$.orderId").isEL("#{orderId}"),
                            jsonPath("$.sku").isEL("#{sku}")));

    private KafkaActions() {
    }
}
