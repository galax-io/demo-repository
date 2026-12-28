package org.galaxio.performance

import io.gatling.core.Predef._
import io.gatling.core.protocol.Protocol
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.jdbc.Predef._

import scala.concurrent.duration.DurationInt

package object jdbcorders {

  @scala.annotation.nowarn("cat=deprecation")
  val jdbcProtocol: Protocol = DB
    .url(getStringParam("dbUrl"))
    .username(getStringParam("dbUser"))
    .password(getStringParam("dbPassword"))
    .connectionTimeout(10.seconds)
    .maximumPoolSize(10)
    .protocolBuilder
}
