package org.galaxio.performance.demo.orders;

import io.gatling.javaapi.core.OpenInjectionStep;
import io.gatling.javaapi.core.Simulation;
import org.galaxio.gatling.javaapi.Utility;
import org.galaxio.performance.demo.orders.scenarios.OrderScenario;

import static io.gatling.javaapi.core.CoreDsl.atOnceUsers;
import static io.gatling.javaapi.core.CoreDsl.constantUsersPerSec;
import static io.gatling.javaapi.core.CoreDsl.rampUsersPerSec;
import static org.galaxio.gatling.javaapi.SimulationConfig.intensity;
import static org.galaxio.gatling.javaapi.SimulationConfig.rampDuration;
import static org.galaxio.gatling.javaapi.SimulationConfig.stageDuration;
import static org.galaxio.gatling.javaapi.SimulationConfig.testDuration;

/**
 * A steady stream of customers. Picatinny turns {@code intensity = "60 rpm"} into one customer per second, and
 * {@code Utility.banner} prints the load profile before the start.
 */
public class Stability extends Simulation {

    private static final OpenInjectionStep[] customers = {
            rampUsersPerSec(0).to(intensity()).during(rampDuration()),
            constantUsersPerSec(intensity()).during(stageDuration())
    };

    {
        Utility.banner(customers);

        setUp(OrderScenario.prepareDatabase.injectOpen(atOnceUsers(1))
                .andThen(OrderScenario.order.injectOpen(customers)))
                .protocols(Protocols.HTTP, Protocols.JDBC, Protocols.KAFKA, Protocols.AMQP)
                .maxDuration(testDuration());
    }
}
