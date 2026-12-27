# Tutorial: Write to PostgreSQL in Transactions and Call a Procedure

In this tutorial our load test will do what a shop does: write an order and its items in one transaction, and pay for the order with a stored procedure. `gatling-jdbc-plugin` runs both as single requests, so we see their time and their errors in the report.

We continue where [Load-Test PostgreSQL with `gatling-jdbc-plugin`](jdbc.md) ended: the package `jdbcorders` is in `demo-repository`, and the systems are running. The simulations run in the Galaxio runtime image; [your own image or `sbt`](setup.md#use-your-own-tools) works as well.

## 1. Write an Order with Its Items

An order with two items is three rows in two tables. All three must be written, or none: an order without items is of no use to anybody.

We replace `src/test/scala/org/galaxio/performance/jdbcorders/cases/JdbcActions.scala`:

```scala
package org.galaxio.performance.jdbcorders.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.jdbc.actions.actions.Columns

object JdbcActions {

  private val giftQuantity = getIntParam("giftQuantity", 1)

  val createTables: ChainBuilder = exec(
    jdbc("JDBC create tables")
      .rawSql(
        """CREATE TABLE IF NOT EXISTS shop_orders (
          |  order_id TEXT PRIMARY KEY,
          |  status   TEXT NOT NULL
          |);
          |CREATE TABLE IF NOT EXISTS shop_items (
          |  order_id TEXT NOT NULL REFERENCES shop_orders,
          |  sku      TEXT NOT NULL,
          |  quantity INTEGER NOT NULL CHECK (quantity > 0)
          |)""".stripMargin,
      ),
  )

  val placeOrder: ChainBuilder = exec(
    jdbc("JDBC place order").batch(
      insertInto("shop_orders", Columns("order_id", "status"))
        .values("order_id" -> "#{orderId}", "status" -> "NEW"),
      insertInto("shop_items", Columns("order_id", "sku", "quantity"))
        .values("order_id" -> "#{orderId}", "sku"    -> "#{sku}", "quantity" -> "#{quantity}"),
      insertInto("shop_items", Columns("order_id", "sku", "quantity"))
        .values("order_id" -> "#{orderId}", "sku"    -> "gift", "quantity"   -> giftQuantity),
    ),
  )

  val selectItems: ChainBuilder = exec(
    jdbc("JDBC select items")
      .queryP("SELECT sku FROM shop_items WHERE order_id = {id} ORDER BY sku = 'gift'")
      .params("id" -> "#{orderId}")
      .check(
        simpleCheck(_.size == 2),
        allResults.transform(_.head("sku").toString).is("#{sku}"),
      ),
  )
}
```

`batch` takes several inserts and updates, sends them together, and puts them into one transaction. In the report they are one request.

We replace `src/test/scala/org/galaxio/performance/jdbcorders/scenarios/JdbcScenario.scala`:

```scala
package org.galaxio.performance.jdbcorders.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder
import org.galaxio.performance.jdbcorders.cases.JdbcActions

object JdbcScenario {
  def setup(): ScenarioBuilder = scenario("JDBC setup")
    .exec(JdbcActions.createTables)

  def apply(): ScenarioBuilder = scenario("JDBC order flow")
    .feed(OrderFeeder.orders)
    .exec(JdbcActions.placeOrder)
    .exitHereIfFailed
    .exec(JdbcActions.selectItems)
}
```

`Debug` from the previous lesson stays as it is:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DdbUrl=jdbc:postgresql://postgres:5432/postgres "Gatling/testOnly org.galaxio.performance.jdbcorders.Debug" && galaxio report gatling'
```

```text
> JDBC create tables |    1 |    1 |    0
> JDBC place order   |    1 |    1 |    0
> JDBC select items  |    1 |    1 |    0
[info] Simulation Debug successful.
requests    3 (3 ok, 0 failed)
```

## 2. See the Transaction Roll Back

The table accepts only quantities above zero. We ask for zero gifts, so the last of the three inserts fails:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DdbUrl=jdbc:postgresql://postgres:5432/postgres -DgiftQuantity=0 "Gatling/testOnly org.galaxio.performance.jdbcorders.Debug"'
```

```text
> JDBC place order   |    1 |    0 |    1
Global: count of failed events is less than or equal to 0.0 : false (actual : 1.0)
[error] Simulation Debug failed.
```

The command ends with an error, as it should:

```bash
echo $?
```

```text
1
```

The order itself was correct, and its insert came first. Is it in the database? We count the orders without items:

```bash
docker compose exec -T postgres psql -U postgres -c \
  'SELECT count(*) AS orders_without_items FROM shop_orders WHERE order_id NOT IN (SELECT order_id FROM shop_items)'
```

```text
 orders_without_items 
----------------------
                    0
```

Notice the zero: the order was rolled back together with the item that failed.

## 3. Pay with a Stored Procedure

Our shop pays for an order in a procedure of the database: it takes the number of the order, changes its status, and returns how many pieces to send.

We replace `src/test/scala/org/galaxio/performance/jdbcorders/cases/JdbcActions.scala`:

```scala
package org.galaxio.performance.jdbcorders.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.jdbc.actions.actions.Columns

import java.sql.Types

object JdbcActions {

  private val giftQuantity = getIntParam("giftQuantity", 1)

  val createTables: ChainBuilder = exec(
    jdbc("JDBC create tables")
      .rawSql(
        """CREATE TABLE IF NOT EXISTS shop_orders (
          |  order_id TEXT PRIMARY KEY,
          |  status   TEXT NOT NULL
          |);
          |CREATE TABLE IF NOT EXISTS shop_items (
          |  order_id TEXT NOT NULL REFERENCES shop_orders,
          |  sku      TEXT NOT NULL,
          |  quantity INTEGER NOT NULL CHECK (quantity > 0)
          |)""".stripMargin,
      ),
  )

  val createProcedure: ChainBuilder = exec(
    jdbc("JDBC create procedure")
      .rawSql(
        """CREATE OR REPLACE PROCEDURE pay_order(IN paid_order TEXT, OUT pieces INTEGER)
          |LANGUAGE plpgsql AS '
          |BEGIN
          |  UPDATE shop_orders SET status = ''PAID'' WHERE order_id = paid_order;
          |  SELECT sum(quantity) INTO pieces FROM shop_items WHERE order_id = paid_order;
          |END'""".stripMargin,
      ),
  )

  val placeOrder: ChainBuilder = exec(
    jdbc("JDBC place order").batch(
      insertInto("shop_orders", Columns("order_id", "status"))
        .values("order_id" -> "#{orderId}", "status" -> "NEW"),
      insertInto("shop_items", Columns("order_id", "sku", "quantity"))
        .values("order_id" -> "#{orderId}", "sku"    -> "#{sku}", "quantity" -> "#{quantity}"),
      insertInto("shop_items", Columns("order_id", "sku", "quantity"))
        .values("order_id" -> "#{orderId}", "sku"    -> "gift", "quantity"   -> giftQuantity),
    ),
  )

  val payOrder: ChainBuilder = exec(
    jdbc("JDBC pay order")
      .call("pay_order")
      .params("paid_order" -> "#{orderId}")
      .outParams("pieces" -> Types.INTEGER),
  )

  val selectPaidOrder: ChainBuilder = exec(
    jdbc("JDBC select paid order")
      .queryP(
        """SELECT o.status, sum(i.quantity) AS pieces
          |FROM shop_orders o JOIN shop_items i ON i.order_id = o.order_id
          |WHERE o.order_id = {id}
          |GROUP BY o.status""".stripMargin,
      )
      .params("id" -> "#{orderId}")
      .check(
        simpleCheck(_.size == 1),
        allResults.transform(_.head("status").toString).is("PAID"),
        allResults.transform(_.head("pieces").toString).is("#{pieces}"),
      ),
  )
}
```

`call` names the procedure, `params` gives the values that go in, and `outParams` names the values that come back with their SQL types. The answer goes into the session under its name, so the next request can use `#{pieces}`. A call has no checks of its own; we check its work with a query, `selectPaidOrder`.

We replace `src/test/scala/org/galaxio/performance/jdbcorders/scenarios/JdbcScenario.scala`:

```scala
package org.galaxio.performance.jdbcorders.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder
import org.galaxio.performance.jdbcorders.cases.JdbcActions

object JdbcScenario {
  def setup(): ScenarioBuilder = scenario("JDBC setup")
    .exec(JdbcActions.createTables)
    .exec(JdbcActions.createProcedure)

  def apply(): ScenarioBuilder = scenario("JDBC order flow")
    .feed(OrderFeeder.orders)
    .exec(JdbcActions.placeOrder)
    .exitHereIfFailed
    .exec(JdbcActions.payOrder)
    .exitHereIfFailed
    .exec(JdbcActions.selectPaidOrder)
}
```

This time we go straight to the load, with `Stability` from the previous lesson:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DdbUrl=jdbc:postgresql://postgres:5432/postgres "Gatling/testOnly org.galaxio.performance.jdbcorders.Stability" && galaxio report gatling'
```

```text
> JDBC create tables     |    1 |    1 |    0
> JDBC create procedure  |    1 |    1 |    0
> JDBC place order       |   37 |   37 |    0
> JDBC pay order         |   37 |   37 |    0
> JDBC select paid order |   37 |   37 |    0
[info] Simulation Stability successful.
requests    113 (113 ok, 0 failed)
```

Notice that every request has a line of its own, so we see what takes longer: writing the order, paying for it, or reading it.

## What We Have Now

We have a load test that writes in transactions, calls a stored procedure, and checks the result of both. The finished code is in [`examples/tutorials/jdbc-transactions`](../../examples/tutorials/jdbc-transactions): we can compare it with ours.

The documentation of `gatling-jdbc-plugin` has more on [batches and transactions](https://github.com/galax-io/gatling-jdbc-plugin/blob/main/docs/how-to/use-batch-and-transactions.md) and on [procedures and functions](https://github.com/galax-io/gatling-jdbc-plugin/blob/main/docs/how-to/call-stored-procedures.md).
