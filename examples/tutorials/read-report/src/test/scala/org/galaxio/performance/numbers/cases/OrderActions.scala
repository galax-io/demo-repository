package org.galaxio.performance.numbers.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import io.gatling.http.request.builder.HttpRequestBuilder

object OrderActions {

  val openOrder: HttpRequestBuilder = http("Open order")
    .get("#{orderPath}")
    .check(status.is(200))
    .check(jsonPath("$.url").exists)
}
