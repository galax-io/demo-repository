package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig.getStringParam

object AuthActions {

  private val token = getStringParam("token")

  // Put your own way of getting a token here.
  val authorize = exec(
    _.setAll(
      "token" -> token,
    ),
  )
}
