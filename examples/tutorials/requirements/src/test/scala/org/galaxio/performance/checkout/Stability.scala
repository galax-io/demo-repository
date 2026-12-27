package org.galaxio.performance.checkout

import io.gatling.core.Predef._
import org.galaxio.gatling.assertions.opennfr.OpenNfrAssertions
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.profile.ProfileBuilderNew
import org.galaxio.gatling.transactions.Predef._
import org.galaxio.gatling.utils.IntensityConverter.getIntensityFromString
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.checkout.scenarios.CheckoutScenario

class Stability extends SimulationWithTransactions {

  private def injector(usersPerSecond: Double) = Seq(
    rampUsersPerSec(0) to usersPerSecond during rampDuration,
    constantUsersPerSec(usersPerSecond) during stageDuration,
  )

  private val visitors = ProfileBuilderNew
    .buildFromYaml("src/test/resources/profiles/shop.yaml")
    .selectProfile("visitors")
    .toRandomScenario

  private val checkoutIntensity = getIntensityFromString(getStringParam("checkoutIntensity"))

  Utility.banner(injector(intensity))

  setUp(
    visitors.inject(injector(intensity)),
    CheckoutScenario().inject(injector(checkoutIntensity)),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
    .assertions(OpenNfrAssertions.fromYaml("src/test/resources/nfr/shop.yaml"))
}
