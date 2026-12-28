package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._

object AccountActions {

  val signIn = http("GET /bearer")
    .get("/bearer")
    .header("Authorization", s"Bearer ${getStringParam("shopToken")}")
    .check(
      status.is(200),
      jsonPath("$.authenticated").is("true"),
    )
}
