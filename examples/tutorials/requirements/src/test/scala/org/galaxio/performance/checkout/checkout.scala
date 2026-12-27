package org.galaxio.performance

import io.gatling.core.Predef._
import io.gatling.core.protocol.Protocol
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._

package object checkout {

  val httpProtocol: Protocol = http
    .baseUrl(baseUrl)
    .acceptHeader("application/json")
    .contentTypeHeader("application/json")
    .disableFollowRedirect
}
