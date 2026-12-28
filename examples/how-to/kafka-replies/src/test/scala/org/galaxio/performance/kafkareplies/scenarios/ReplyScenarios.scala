package org.galaxio.performance.kafkareplies.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder
import org.galaxio.performance.kafkareplies.cases._

object ReplyScenarios {
  val byKey: ScenarioBuilder    = scenario("By key").feed(OrderFeeder.orders).exec(ReplyByKey.sendOrder)
  val byValue: ScenarioBuilder  = scenario("By value").feed(OrderFeeder.orders).exec(ReplyByValue.sendOrder)
  val byHeader: ScenarioBuilder = scenario("By header").feed(OrderFeeder.orders).exec(ReplyByHeader.sendOrder)
  val noReply: ScenarioBuilder  = scenario("No reply").feed(OrderFeeder.orders).exec(NoReply.sendOrder)
}
