package org.galaxio.performance.limit

import io.gatling.core.Predef._
import io.gatling.core.controller.inject.open.OpenInjectionStep
import org.galaxio.gatling.config.SimulationConfig._

object Injectors {

  val stairs: Seq[OpenInjectionStep] = Seq(
    incrementUsersPerSec(intensity / stagesNumber)
      .times(stagesNumber)
      .eachLevelLasting(stageDuration)
      .separatedByRampsLasting(rampDuration)
      .startingFrom(0),
  )

  val steady: Seq[OpenInjectionStep] = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )
}
