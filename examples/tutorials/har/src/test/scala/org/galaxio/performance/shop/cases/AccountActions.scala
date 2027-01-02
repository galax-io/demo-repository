package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._

object AccountActions {

  val signIn = http("GET /bearer")
    .get("/bearer")
    .header("Authorization", "Bearer #{token}")
    .check(
      status.is(200),
      jsonPath("$.authenticated").is("true"),
    )
}
