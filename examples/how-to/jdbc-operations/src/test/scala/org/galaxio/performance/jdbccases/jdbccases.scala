package org.galaxio.performance

import io.gatling.core.protocol.Protocol
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.jdbc.Predef._

import scala.concurrent.duration.DurationInt

package object jdbccases {

  @scala.annotation.nowarn("cat=deprecation")
  val jdbcProtocol: Protocol = DB
    .url(getStringParam("dbUrl"))
    .username(getStringParam("dbUser"))
    .password(getStringParam("dbPassword"))
    .maximumPoolSize(20)
    .blockingPoolSize(20)
    .connectionTimeout(5.seconds)
    .queryTimeout(2.seconds)
    .protocolBuilder
}
