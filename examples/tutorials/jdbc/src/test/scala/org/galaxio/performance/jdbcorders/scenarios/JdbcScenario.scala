package org.galaxio.performance.jdbcorders.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder
import org.galaxio.performance.jdbcorders.cases.JdbcActions

object JdbcScenario {
  def setup(): ScenarioBuilder = scenario("JDBC setup")
    .exec(JdbcActions.createTable)

  def apply(): ScenarioBuilder = scenario("JDBC order flow")
    .feed(OrderFeeder.orders)
    .exec(JdbcActions.insertOrder)
    .exec(JdbcActions.selectOrder)
}
