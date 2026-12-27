package org.galaxio.performance.demo.orders

import io.gatling.javaapi.core.CoreDsl.atOnceUsers
import io.gatling.javaapi.core.CoreDsl.global
import io.gatling.javaapi.core.Simulation
import org.galaxio.performance.demo.orders.scenarios.OrderScenario
import java.time.Duration

/** One order, to see that the scenario works. The run passes when all seven requests were sent and none failed. */
class Debug : Simulation() {

    init {
        setUp(
            OrderScenario.prepareDatabase.injectOpen(atOnceUsers(1))
                .andThen(OrderScenario.order.injectOpen(atOnceUsers(1))),
        )
            .protocols(
                Protocols.httpProtocol,
                Protocols.jdbcProtocol,
                Protocols.kafkaProtocol,
                Protocols.amqpProtocol,
            )
            .maxDuration(Duration.ofMinutes(1))
            .assertions(
                global().failedRequests().count().shouldBe(0L),
                global().successfulRequests().count().shouldBe(7L),
            )
    }
}
