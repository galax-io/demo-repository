package org.galaxio.performance.limit

import io.gatling.core.Predef._
import org.galaxio.gatling.assertions.opennfr.OpenNfrAssertions
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.limit.scenarios.CatalogScenario

class Stability extends Simulation {

  Utility.banner(Injectors.steady)

  setUp(
    CatalogScenario().inject(Injectors.steady),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
    .assertions(OpenNfrAssertions.fromYaml("src/test/resources/nfr/catalog.yaml"))
}
