package org.galaxio.performance.avroorders.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.avroorders.cases._
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder

object AvroScenarios {
  val asRecord: ScenarioBuilder = scenario("As a record").feed(OrderFeeder.orders).exec(OrderAsRecord.sendOrder)
  val asClass: ScenarioBuilder  = scenario("As a class").feed(OrderFeeder.orders).exec(OrderAsClass.sendOrder)
}
