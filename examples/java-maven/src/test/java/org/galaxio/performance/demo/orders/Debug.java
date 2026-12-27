package org.galaxio.performance.demo.orders;

import io.gatling.javaapi.core.Simulation;
import org.galaxio.performance.demo.orders.scenarios.OrderScenario;

import java.time.Duration;

import static io.gatling.javaapi.core.CoreDsl.atOnceUsers;
import static io.gatling.javaapi.core.CoreDsl.global;

/**
 * One order, to see that the scenario works. The run passes when all seven requests were sent and none failed.
 */
public class Debug extends Simulation {

    {
        setUp(OrderScenario.prepareDatabase.injectOpen(atOnceUsers(1))
                .andThen(OrderScenario.order.injectOpen(atOnceUsers(1))))
                .protocols(Protocols.HTTP, Protocols.JDBC, Protocols.KAFKA, Protocols.AMQP)
                .maxDuration(Duration.ofMinutes(1))
                .assertions(
                        global().failedRequests().count().is(0L),
                        global().successfulRequests().count().is(7L));
    }
}
