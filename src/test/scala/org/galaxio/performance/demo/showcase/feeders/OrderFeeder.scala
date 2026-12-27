package org.galaxio.performance.demo.showcase.feeders

import io.gatling.core.feeder.Feeder
import org.galaxio.gatling.feeders.faker.Predef._
import org.galaxio.gatling.feeders.faker._

object OrderFeeder {

  /** Picatinny's `GeneratedFeeder` makes an endless feeder from named `Faker` generators: every virtual user gets a new record,
    * and the feeder never runs out. The `orderId` is a UUID, so it is safe as a JDBC primary key, a Kafka key and an AMQP
    * `messageId`.
    *
    * {{{
    * orderId    -> 7059a9ef-d159-4d90-9567-1bd40c890e6e
    * customerId -> customer-cc187f16-2b5d-42bf-a3c9-b4a19d58b978
    * sku        -> sku-PfGC73noLd
    * quantity   -> 3
    * }}}
    */
  val orders: Feeder[Any] = GeneratedFeeder(
    "orderId"    -> Faker.uuid.string,
    "customerId" -> Faker.uuid.string.map(id => s"customer-$id"),
    "sku"        -> Faker.commerce.sku("sku"),
    "quantity"   -> Faker.number.int(1, 3),
  )
}
