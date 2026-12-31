# How to Load-Test Typical Database Operations

Use this guide when your test has to do what your application does with its database. Find your case:

| You want to | Use |
| --- | --- |
| write several rows together, or none | [`batch`](#write-several-rows-together) |
| find a row, check it, and use its value in the next request | [`queryP` with checks](#read-check-and-reuse) |
| read many rows without filling the memory | [`maxRows`](#read-many-rows) |
| run a procedure or a function | [`call` and `rawCall`](#call-a-procedure-or-a-function) |
| wait like your application waits | [pool and timeouts](#set-the-pool-and-the-timeouts) |

You need the demo project with its systems running: [Set Up the Demo Project](../tutorials/setup.md). The simulations run in the Galaxio runtime image; [your own image or `sbt`](../tutorials/setup.md#use-your-own-tools) works as well.

## Set the Pool and the Timeouts

Take the numbers from your application: with a larger pool the test measures a load that never reaches the database in real life. Create `src/test/scala/org/galaxio/performance/jdbccases/jdbccases.scala`:

```scala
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
```

- `maximumPoolSize`: the number of connections, so how many requests reach the database at the same time.
- `blockingPoolSize`: the number of threads of the plugin that run statements. Without the call it equals `maximumPoolSize`. All other requests wait for a free thread, and the waiting is part of their response time. This queue has no time limit: an overloaded pool shows as growing response times, not as errors, so [require a response time](../tutorials/requirements.md) if that must fail the test. Keep the two numbers equal: with fewer threads some connections stay unused, and with more threads a request can fail while it waits `connectionTimeout` for a connection.
- `connectionTimeout`: how long a request waits when the pool cannot give it a connection, for example when the database is down or refuses more connections.
- `queryTimeout`: how long a statement may run before the driver stops it.

Newer releases of the plugin mark these calls as deprecated, and the project treats a warning as an error. `@scala.annotation.nowarn` keeps it building until the next major release replaces the calls.

## Prepare the Tables

The examples work with orders and their items. Create `src/test/scala/org/galaxio/performance/jdbccases/cases/ShopSchema.scala`:

```scala
package org.galaxio.performance.jdbccases.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._

@scala.annotation.nowarn("cat=deprecation")
object ShopSchema {

  val create: ChainBuilder = exec(
    jdbc("Create schema").rawSql(
      """CREATE TABLE IF NOT EXISTS shop_orders (
        |  order_id TEXT PRIMARY KEY,
        |  customer TEXT NOT NULL,
        |  status   TEXT NOT NULL
        |);
        |CREATE TABLE IF NOT EXISTS shop_items (
        |  order_id TEXT NOT NULL REFERENCES shop_orders,
        |  sku      TEXT NOT NULL,
        |  quantity INTEGER NOT NULL CHECK (quantity > 0)
        |);
        |CREATE OR REPLACE PROCEDURE pay_order(IN paid_order TEXT, OUT pieces INTEGER)
        |LANGUAGE plpgsql AS '
        |BEGIN
        |  UPDATE shop_orders SET status = ''PAID'' WHERE order_id = paid_order;
        |  SELECT sum(quantity) INTO pieces FROM shop_items WHERE order_id = paid_order;
        |END';
        |CREATE OR REPLACE FUNCTION order_pieces(counted_order TEXT) RETURNS INTEGER
        |LANGUAGE sql AS 'SELECT sum(quantity)::INTEGER FROM shop_items WHERE order_id = counted_order'
        |""".stripMargin,
    ),
  )
}
```

## Write Several Rows Together

`batch` puts its inserts and updates into one transaction: if one of them fails, none is written. In the report they are one request. Create `src/test/scala/org/galaxio/performance/jdbccases/cases/WriteTogether.scala`:

```scala
package org.galaxio.performance.jdbccases.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.jdbc.actions.actions.Columns

@scala.annotation.nowarn("cat=deprecation")
object WriteTogether {

  val placeOrder: ChainBuilder = exec(
    jdbc("Place order").batch(
      insertInto("shop_orders", Columns("order_id", "customer", "status"))
        .values("order_id"             -> "#{orderId}", "customer" -> "#{customerId}", "status" -> "NEW"),
      insertInto("shop_items", Columns("order_id", "sku", "quantity"))
        .values("order_id"             -> "#{orderId}", "sku"      -> "#{sku}", "quantity"      -> "#{quantity}"),
      update("shop_orders")
        .set("status" -> "CONFIRMED")
        .where("order_id = {id}", "id" -> "#{orderId}"),
    ),
  )
}
```

Give values of the user to `where` as parameters, like `{id}` here. The plugin refuses `#{orderId}` inside the text of the condition, because it would become part of the SQL.

A transaction cannot last over several requests: what belongs together goes into one `batch` or into a procedure.

## Read, Check, and Reuse

`queryP` sends the values separately from the SQL. `saveAs` keeps a value of the answer for the next request. Create `src/test/scala/org/galaxio/performance/jdbccases/cases/ReadAndReuse.scala`:

```scala
package org.galaxio.performance.jdbccases.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._

@scala.annotation.nowarn("cat=deprecation")
object ReadAndReuse {

  val findOrder: ChainBuilder = exec(
    jdbc("Find order of customer")
      .queryP("SELECT order_id, status FROM shop_orders WHERE customer = {customer}")
      .params("customer" -> "#{customerId}")
      .check(
        simpleCheck(_.size == 1),
        allResults.transform(_.head("status").toString).is("CONFIRMED"),
        allResults.transform(_.head("order_id").toString).saveAs("foundOrder"),
      ),
  )

  val readItems: ChainBuilder = exec(
    jdbc("Read items of found order")
      .queryP("SELECT sku FROM shop_items WHERE order_id = {id}")
      .params("id" -> "#{foundOrder}")
      .check(allResults.transform(_.map(_("sku")).mkString(",")).is("#{sku}")),
  )
}
```

If the rows do not matter, leave `check` out: the plugin then reads the answer without keeping it.

## Read Many Rows

`maxRows` guards the test: if the answer has more rows, the request fails instead of filling the memory of the load generator. Create `src/test/scala/org/galaxio/performance/jdbccases/cases/ReadMany.scala`:

```scala
package org.galaxio.performance.jdbccases.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._

@scala.annotation.nowarn("cat=deprecation")
object ReadMany {

  val latestOrders: ChainBuilder = exec(
    jdbc("Read a page of orders")
      .query("SELECT order_id, status FROM shop_orders ORDER BY order_id LIMIT 50")
      .maxRows(50)
      .check(simpleCheck(_.nonEmpty)),
  )
}
```

## Call a Procedure or a Function

`call` is for procedures. `rawCall` takes the text of the call as you write it, which a function needs. Create `src/test/scala/org/galaxio/performance/jdbccases/cases/CallDatabaseCode.scala`:

```scala
package org.galaxio.performance.jdbccases.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._

import java.sql.Types

@scala.annotation.nowarn("cat=deprecation")
object CallDatabaseCode {

  val payOrder: ChainBuilder = exec(
    jdbc("Pay order")
      .call("pay_order")
      .params("paid_order" -> "#{orderId}")
      .outParams("pieces" -> Types.INTEGER),
  )

  val countPieces: ChainBuilder = exec(
    jdbc("Count pieces")
      .rawCall("{ {counted} = call order_pieces({id}) }")
      .params("id" -> "#{orderId}")
      .outParams("counted" -> Types.INTEGER),
  )

  val checkPaid: ChainBuilder = exec(
    jdbc("Check paid order")
      .queryP("SELECT status FROM shop_orders WHERE order_id = {id}")
      .params("id" -> "#{orderId}")
      .check(allResults.transform(_.map(_("status")).mkString(",")).is("PAID")),
  )
}
```

Every value of `outParams` goes into the session under its name: after these requests, `#{pieces}` and `#{counted}` are ready to use. A call has no checks, so check its work with a query.

## Run It

Create `src/test/scala/org/galaxio/performance/jdbccases/scenarios/ShopScenarios.scala`:

```scala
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
```

Create `src/test/scala/org/galaxio/performance/jdbccases/Debug.scala`:

```scala
package org.galaxio.performance.jdbccases

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.jdbccases.scenarios.ShopScenarios

class Debug extends Simulation {

  setUp(
    ShopScenarios.setup.inject(atOnceUsers(1)).andThen(ShopScenarios.order.inject(atOnceUsers(5))),
  ).protocols(jdbcProtocol)
    .maxDuration(testDuration)
    .assertions(global.failedRequests.count.is(0))
}
```

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DdbUrl=jdbc:postgresql://postgres:5432/postgres "Gatling/testOnly org.galaxio.performance.jdbccases.Debug" && galaxio report gatling'
```

```text
> Place order               |    5 |    5 |    0
> Find order of customer    |    5 |    5 |    0
> Read items of found order |    5 |    5 |    0
> Read a page of orders     |    5 |    5 |    0
> Pay order                 |    5 |    5 |    0
> Count pieces              |    5 |    5 |    0
> Check paid order          |    5 |    5 |    0
[info] Simulation Debug successful.
```

## If a Request Fails

For an error of the database, the report shows only its type and code. A failed `check` is different: it shows the value that it found, so check no personal data if you share the report.

| Error in the report | What it means |
| --- | --- |
| `SQLTransientConnectionException` | no connection within `connectionTimeout`: the database is down or refuses more connections |
| `PSQLException [SQLState=57014...]` | PostgreSQL stopped the statement after `queryTimeout` |
| `BatchUpdateException [SQLState=23514...]` | a value breaks a `CHECK` of the table; the whole batch was rolled back |
| `MaxRowsExceededException` | the answer has more rows than `maxRows` |

To see the full message of the database, [turn on the `DEBUG` log of the plugin](https://github.com/galax-io/gatling-jdbc-plugin/blob/main/docs/how-to/configure-pool-and-debug-logging.md#enable-debug-logging-to-inspect-raw-sql-errors) for a run with test data.

The finished code is in [`examples/how-to/jdbc-operations`](../../examples/how-to/jdbc-operations). Everything else is in the [documentation of `gatling-jdbc-plugin`](https://github.com/galax-io/gatling-jdbc-plugin).
