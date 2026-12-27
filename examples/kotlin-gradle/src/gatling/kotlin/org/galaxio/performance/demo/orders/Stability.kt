package org.galaxio.performance.demo.orders

import io.gatling.javaapi.core.CoreDsl.atOnceUsers
import io.gatling.javaapi.core.CoreDsl.constantUsersPerSec
import io.gatling.javaapi.core.CoreDsl.rampUsersPerSec
import io.gatling.javaapi.core.Simulation
import org.galaxio.gatling.javaapi.SimulationConfig.intensity
import org.galaxio.gatling.javaapi.SimulationConfig.rampDuration
import org.galaxio.gatling.javaapi.SimulationConfig.stageDuration
import org.galaxio.gatling.javaapi.SimulationConfig.testDuration
import org.galaxio.gatling.javaapi.Utility
import org.galaxio.performance.demo.orders.scenarios.OrderScenario

/**
 * A steady stream of customers. Picatinny turns `intensity = "60 rpm"` into one customer per second, and
 * `Utility.banner` prints the load profile before the start.
 */
class Stability : Simulation() {

    private val customers = arrayOf(
        rampUsersPerSec(0.0).to(intensity()).during(rampDuration()),
        constantUsersPerSec(intensity()).during(stageDuration()),
    )

    init {
        Utility.banner(*customers)

        setUp(
            OrderScenario.prepareDatabase.injectOpen(atOnceUsers(1))
                .andThen(OrderScenario.order.injectOpen(*customers)),
        )
            .protocols(
                Protocols.httpProtocol,
                Protocols.jdbcProtocol,
                Protocols.kafkaProtocol,
                Protocols.amqpProtocol,
            )
            .maxDuration(testDuration())
    }
}
