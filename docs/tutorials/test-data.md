# Tutorial: Give Every User the Right Data

In this tutorial we will load a shop with orders that need three kinds of data: numbers that nobody has used before, customers that the shop already knows, and vouchers that work only once. We will take each from the right place: a generator, a file, and Redis. `gatling-picatinny` provides the first and the last.

We continue in `demo-repository`, which we prepared in [Set Up the Demo Project](setup.md): the systems are running and the project is compiled. The simulations run in the Galaxio runtime image; [your own image or `sbt`](setup.md#use-your-own-tools) works as well. The shop is played by `httpbin`: it accepts any request and sends it back, so we can check what we sent.

## 1. Describe the Data

The question for each value is: does the shop have to know it already?

| Value | Does the shop know it? | Where we take it |
| --- | --- | --- |
| number and amount of the order | no, it stores what we send | a generator: it never ends |
| customer | yes, an unknown customer gets an error | a file with real customers, read again from the beginning when it ends |
| voucher | yes, and each works only once | first a file, and then we will see |

We create `src/test/resources/data/customers.csv`:

```csv
customerId,city
customer-1001,Berlin
customer-1002,Madrid
customer-1003,Oslo
customer-1004,Lisbon
customer-1005,Vienna
```

We create `src/test/resources/data/vouchers.csv`:

```csv
voucher
VOUCHER-01
VOUCHER-02
VOUCHER-03
VOUCHER-04
VOUCHER-05
VOUCHER-06
VOUCHER-07
VOUCHER-08
VOUCHER-09
VOUCHER-10
VOUCHER-11
VOUCHER-12
VOUCHER-13
VOUCHER-14
VOUCHER-15
VOUCHER-16
VOUCHER-17
VOUCHER-18
VOUCHER-19
VOUCHER-20
```

And the feeders. We create `src/test/scala/org/galaxio/performance/vouchers/feeders/OrderFeeders.scala`:

```scala
package org.galaxio.performance.vouchers.feeders

import io.gatling.core.Predef._
import io.gatling.core.feeder.{Feeder, FeederBuilder}
import org.galaxio.gatling.feeders.faker.Predef._
import org.galaxio.gatling.feeders.faker._

object OrderFeeders {
  val orders: Feeder[Any] = GeneratedFeeder(
    "orderId" -> Faker.uuid.string,
    "amount"  -> Faker.finance.amount(BigDecimal(10), BigDecimal(500)),
  )

  val customers: FeederBuilder = csv("data/customers.csv").circular

  val vouchers: FeederBuilder = csv("data/vouchers.csv").queue
}
```

`GeneratedFeeder` and `Faker` invent a new order for every user. The two files differ in the last word: `circular` starts again after the last line, and `queue` gives every line once.

## 2. Place an Order with a Voucher

The connection. We create `src/test/scala/org/galaxio/performance/vouchers/vouchers.scala`:

```scala
package org.galaxio.performance

import io.gatling.core.Predef._
import io.gatling.core.protocol.Protocol
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._

package object vouchers {

  val httpProtocol: Protocol = http
    .baseUrl(baseUrl)
    .acceptHeader("application/json")
    .contentTypeHeader("application/json")
    .disableFollowRedirect
}
```

The request. We create `src/test/scala/org/galaxio/performance/vouchers/cases/OrderActions.scala`:

```scala
package org.galaxio.performance.vouchers.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import io.gatling.http.request.builder.HttpRequestBuilder

object OrderActions {

  val placeOrder: HttpRequestBuilder = http("Place order")
    .post("/anything/orders")
    .body(
      StringBody(
        """{"orderId": "#{orderId}", "customerId": "#{customerId}", "amount": "#{amount}", "voucher": "#{voucher}"}""",
      ),
    )
    .check(status.is(200))
    .check(jsonPath("$.json.orderId").is("#{orderId}"))
    .check(jsonPath("$.json.customerId").is("#{customerId}"))
    .check(jsonPath("$.json.voucher").is("#{voucher}"))
}
```

The scenario takes one record from each feeder. We create `src/test/scala/org/galaxio/performance/vouchers/scenarios/OrderScenario.scala`:

```scala
package org.galaxio.performance.vouchers.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.vouchers.cases.OrderActions
import org.galaxio.performance.vouchers.feeders.OrderFeeders

object OrderScenario {
  def apply(): ScenarioBuilder = scenario("Customer with a voucher")
    .feed(OrderFeeders.orders)
    .feed(OrderFeeders.customers)
    .feed(OrderFeeders.vouchers)
    .exec(OrderActions.placeOrder)
}
```

And the simulation. We create `src/test/scala/org/galaxio/performance/vouchers/Stability.scala`:

```scala
package org.galaxio.performance.vouchers

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.vouchers.scenarios.OrderScenario

class Stability extends Simulation {

  setUp(
    OrderScenario().inject(constantUsersPerSec(intensity) during stageDuration),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )
}
```

We send two customers per second for 15 seconds, 30 in all:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://httpbin:8080 -DredisHost=redis -Dintensity="2 rps" -DstageDuration=15s "Gatling/testOnly org.galaxio.performance.vouchers.Stability"'
```

```text
[error] Simulation Stability failed.
```

```bash
echo $?
```

```text
1
```

The shop did nothing wrong. Above that line we find the reason: `Feeder csv(vouchers.csv) is now empty, stopping engine`. We have 20 vouchers for 30 customers, and Gatling stopped the whole test when the file ended.

We could write a longer file. But a file has a second problem: the next run reads it from the beginning, and offers the shop vouchers that are already used.

## 3. Keep the Vouchers in Redis

Redis holds a list outside of the test, and gives every element away once, no matter who asks. It is already running in our stand. We put 100 vouchers into it:

```bash
docker compose exec -T redis sh -c "seq -w 1 100 | sed 's/^/VOUCHER-/' | xargs redis-cli RPUSH vouchers"
```

```text
100
```

Picatinny runs Redis commands as steps of a scenario. We create `src/test/scala/org/galaxio/performance/vouchers/cases/VoucherActions.scala`:

```scala
package org.galaxio.performance.vouchers.cases

import com.redis.RedisClientPool
import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.redis.RedisActionBuilder._

object VoucherActions {

  private val redis = new RedisClientPool(getStringParam("redisHost"), getIntParam("redisPort"))

  val takeVoucher: ChainBuilder = exec(
    redis.LPOP("vouchers").saveAs("voucher").requestName("Take voucher"),
  )
}
```

`LPOP` takes the first element out of the list, `saveAs` keeps it in the session, and `requestName` shows the command in the report, so we see that Redis is not what slows us down.

The vouchers leave the feeders. We replace `src/test/scala/org/galaxio/performance/vouchers/feeders/OrderFeeders.scala`:

```scala
package org.galaxio.performance.vouchers.feeders

import io.gatling.core.Predef._
import io.gatling.core.feeder.{Feeder, FeederBuilder}
import org.galaxio.gatling.feeders.faker.Predef._
import org.galaxio.gatling.feeders.faker._

object OrderFeeders {
  val orders: Feeder[Any] = GeneratedFeeder(
    "orderId" -> Faker.uuid.string,
    "amount"  -> Faker.finance.amount(BigDecimal(10), BigDecimal(500)),
  )

  val customers: FeederBuilder = csv("data/customers.csv").circular
}
```

And we replace `src/test/scala/org/galaxio/performance/vouchers/scenarios/OrderScenario.scala`:

```scala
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
```

The line `exitHereIf` is important. When the list is empty, `LPOP` finds nothing, and the session has no `voucher`. Gatling cannot build the order then, and it does *not* count this as a failed request: the test would be green with orders missing. So a customer without a voucher leaves, and we compare the two numbers in the report.

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://httpbin:8080 -DredisHost=redis -Dintensity="2 rps" -DstageDuration=15s "Gatling/testOnly org.galaxio.performance.vouchers.Stability" && galaxio report gatling'
```

```text
> Take voucher | 30 | 30 | 0
> Place order  | 30 | 30 | 0
[info] Simulation Stability successful.
requests    60 (60 ok, 0 failed)
```

Notice that both numbers are 30: every customer got a voucher, and every voucher became an order. We ask Redis how many are left:

```bash
docker compose exec -T redis redis-cli LLEN vouchers
```

```text
70
```

The next run begins with the 31st voucher, not with the first. The same holds when several computers send the load at the same time: they all take from one list.

## What We Have Now

We know where to take data from:

| The system... | Take it from |
| --- | --- |
| stores whatever we send | `GeneratedFeeder` with `Faker` |
| must know the value, and it may be used again | a file with `circular` or `random` |
| must know the value, and it works only once | a list in Redis |

The finished code is in [`examples/tutorials/test-data`](../../examples/tutorials/test-data): we can compare it with ours.

For data that comes from other systems, such as Vault or an HTTP service, see [Feeders](../reference/feeders.md). Everything that `Faker` can invent is in the [documentation of `gatling-picatinny`](https://github.com/galax-io/gatling-picatinny/blob/main/docs/reference/faker-api.md).
