package org.galaxio.performance.jdbccases.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder
import org.galaxio.performance.jdbccases.cases._

object ShopScenarios {
  val setup: ScenarioBuilder = scenario("Setup").exec(ShopSchema.create)

  val order: ScenarioBuilder = scenario("Order")
    .feed(OrderFeeder.orders)
    .exec(WriteTogether.placeOrder)
    .exitHereIfFailed
    .exec(ReadAndReuse.findOrder)
    .exitHereIfFailed
    .exec(ReadAndReuse.readItems)
    .exec(ReadMany.latestOrders)
    .exec(CallDatabaseCode.payOrder)
    .exec(CallDatabaseCode.countPieces)
    .exec(CallDatabaseCode.checkPaid)
}
