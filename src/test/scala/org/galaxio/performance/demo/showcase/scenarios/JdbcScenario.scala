package org.galaxio.performance.demo.showcase.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.cases.JdbcActions
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder

object JdbcScenario {
  // Runs once before the load population via `andThen` in showcase.scala to create demo_orders.
  def setup(): ScenarioBuilder = scenario("JDBC setup").exec(JdbcActions.createTable)
  def apply(): ScenarioBuilder = new JdbcScenario().scn
}

class JdbcScenario {

  val scn: ScenarioBuilder = scenario("JDBC order flow")
    .feed(OrderFeeder.orders)
    .exec(JdbcActions.insertOrder)
    .exec(JdbcActions.selectOrder)
}
