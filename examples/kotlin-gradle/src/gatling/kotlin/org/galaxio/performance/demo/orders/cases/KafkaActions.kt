@file:Suppress("DEPRECATION")

package org.galaxio.performance.demo.orders.cases

import io.gatling.javaapi.core.ChainBuilder
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.jsonPath
import org.galaxio.gatling.kafka.javaapi.KafkaDsl.kafka
import org.galaxio.performance.demo.orders.Protocols.kafkaTopic

object KafkaActions {

    /**
     * Sends the order and waits for it on the same topic, which proves the delivery without a service that answers. The
     * plugin finds the message of each virtual user by its key, the `orderId`.
     */
    val orderRoundTrip: ChainBuilder = exec(
        kafka("Kafka order round trip")
            .requestReply()
            .requestTopic(kafkaTopic)
            .replyTopic(kafkaTopic)
            .send("#{orderId}", OrderPayload.order)
            .check(
                jsonPath("$.orderId").isEL("#{orderId}"),
                jsonPath("$.sku").isEL("#{sku}"),
            ),
    )
}
