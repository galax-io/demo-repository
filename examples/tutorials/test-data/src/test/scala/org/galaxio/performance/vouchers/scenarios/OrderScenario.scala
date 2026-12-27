package org.galaxio.performance.vouchers.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.vouchers.cases.{OrderActions, VoucherActions}
import org.galaxio.performance.vouchers.feeders.OrderFeeders

object OrderScenario {
  def apply(): ScenarioBuilder = scenario("Customer with a voucher")
    .feed(OrderFeeders.orders)
    .feed(OrderFeeders.customers)
    .exec(VoucherActions.takeVoucher)
    .exitHereIf(session => !session.contains("voucher"))
    .exec(OrderActions.placeOrder)
}
