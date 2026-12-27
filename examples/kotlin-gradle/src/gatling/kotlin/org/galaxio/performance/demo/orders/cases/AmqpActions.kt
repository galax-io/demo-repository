package org.galaxio.performance.demo.orders.cases

import io.gatling.javaapi.core.ChainBuilder
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.jsonPath
import org.galaxio.gatling.amqp.javaapi.AmqpDsl.amqp
import org.galaxio.performance.demo.orders.Protocols.amqpQueue

object AmqpActions {

    /** The same round trip through RabbitMQ. Here the plugin finds the message of each virtual user by its `messageId`. */
    val orderRoundTrip: ChainBuilder = exec(
        amqp("AMQP order round trip")
            .requestReply()
            .queueExchange(amqpQueue)
            .replyExchange(amqpQueue)
            .textMessage(OrderPayload.order)
            .messageId("#{orderId}")
            .contentType("application/json")
            .check(
                jsonPath("$.orderId").isEL("#{orderId}"),
                jsonPath("$.sku").isEL("#{sku}"),
            ),
    )
}
