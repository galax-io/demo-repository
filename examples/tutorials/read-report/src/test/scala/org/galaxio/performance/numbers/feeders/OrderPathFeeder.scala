package org.galaxio.performance.numbers.feeders

import io.gatling.core.Predef._
import io.gatling.core.feeder.FeederBuilder

object OrderPathFeeder {
  private val small = Map("orderPath" -> "/get")
  private val large = Map("orderPath" -> "/delay/1")

  val orders: FeederBuilder = (Vector.fill(9)(small) :+ large).circular
}
