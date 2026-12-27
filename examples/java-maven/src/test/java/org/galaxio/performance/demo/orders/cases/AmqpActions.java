package org.galaxio.performance.demo.orders.cases;

import io.gatling.javaapi.core.ChainBuilder;

import static io.gatling.javaapi.core.CoreDsl.exec;
import static io.gatling.javaapi.core.CoreDsl.jsonPath;
import static org.galaxio.gatling.amqp.javaapi.AmqpDsl.amqp;
import static org.galaxio.performance.demo.orders.Protocols.AMQP_QUEUE;

public final class AmqpActions {

    /**
     * The same round trip through RabbitMQ. Here the plugin finds the message of each virtual user by its
     * {@code messageId}.
     */
    public static final ChainBuilder orderRoundTrip = exec(
            amqp("AMQP order round trip")
                    .requestReply()
                    .queueExchange(AMQP_QUEUE)
                    .replyExchange(AMQP_QUEUE)
                    .textMessage(OrderPayload.ORDER)
                    .messageId("#{orderId}")
                    .contentType("application/json")
                    .check(
                            jsonPath("$.orderId").isEL("#{orderId}"),
                            jsonPath("$.sku").isEL("#{sku}")));

    private AmqpActions() {
    }
}
