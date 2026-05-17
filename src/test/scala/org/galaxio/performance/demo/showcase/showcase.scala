package org.galaxio.performance.demo

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._

import scala.concurrent.duration.FiniteDuration

package object showcase {

  val pacing: FiniteDuration = getDurationParam("pacing")
  val scenarioName: String   = getStringParam("scenarioName")

  val httpProtocol = http
    .baseUrl(baseUrl)
    .acceptHeader("application/json, text/html;q=0.9,*/*;q=0.8")
    .contentTypeHeader("application/json")
    .userAgentHeader("galaxio-gatling-demo")
    .disableFollowRedirect
}
