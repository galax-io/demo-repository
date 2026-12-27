# Tutorial: Load-Test PostgreSQL with `gatling-jdbc-plugin`

In this tutorial we will write a simulation that inserts orders into PostgreSQL, reads them back, and checks the rows. Each step uses one more part of `gatling-jdbc-plugin`.

We continue in the terminal where we finished [Set Up the Demo Project](setup.md): the systems are running, and the command `simulate` is defined.

## 1. Insert an Order

We create the file `OrdersJdbc.scala`:

```bash
cat > src/test/scala/org/galaxio/performance/tutorial/OrdersJdbc.scala <<'EOF'
package org.galaxio.performance.tutorial

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig.getIntParam
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.jdbc.actions.actions.Columns
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder

import scala.concurrent.duration.DurationInt

class OrdersJdbc extends Simulation {

  private val postgres = DB
    .url("jdbc:postgresql://postgres:5432/postgres")
    .username("postgres")
    .password("postgres")
    .maximumPoolSize(10)
    .protocolBuilder

  private val createTable = jdbc("create table")
    .rawSql("CREATE TABLE IF NOT EXISTS tutorial_orders (order_id TEXT PRIMARY KEY, sku TEXT, quantity INTEGER)")

  private val insertOrder = jdbc("insert order")
    .insertInto("tutorial_orders", Columns("order_id", "sku", "quantity"))
    .values("order_id" -> "#{orderId}", "sku" -> "#{sku}", "quantity" -> "#{quantity}")

  private val setup  = scenario("Setup").exec(createTable)
  private val orders = scenario("Orders").feed(OrderFeeder.orders).exec(insertOrder)

  setUp(
    setup
      .inject(atOnceUsers(1))
      .andThen(orders.inject(rampUsers(getIntParam("users", 1)).during(10.seconds))),
  ).protocols(postgres)
    .assertions(global.failedRequests.count.is(0))
}
EOF
```

The plugin gives us three things here:

- `DB` describes the connection. `maximumPoolSize(10)` lets all users share at most 10 connections.
- `rawSql` sends a statement as it is.
- `insertInto` with `values` builds the `INSERT` and takes the values from the session of the user: `#{orderId}` is different for everyone.

We run it:

```bash
simulate OrdersJdbc
```

Near the end of the output we find our requests, with the columns total, successful, and failed, and then the verdict:

```text
> create table |    1 |    1 |    0
> insert order |    1 |    1 |    0
Global: count of failed events is 0.0 : true (actual : 0.0)
```

Notice that the names in the report are the ones we gave to `jdbc(...)`.

## 2. Read It Back and Check It

An `INSERT` without an error does not tell us what is in the table. We add a request that reads the order and checks it. This is the whole file again, with `selectOrder` as the new part:

```bash
cat > src/test/scala/org/galaxio/performance/tutorial/OrdersJdbc.scala <<'EOF'
package org.galaxio.performance.tutorial

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig.getIntParam
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.jdbc.actions.actions.Columns
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder

import scala.concurrent.duration.DurationInt

class OrdersJdbc extends Simulation {

  private val postgres = DB
    .url("jdbc:postgresql://postgres:5432/postgres")
    .username("postgres")
    .password("postgres")
    .maximumPoolSize(10)
    .protocolBuilder

  private val createTable = jdbc("create table")
    .rawSql("CREATE TABLE IF NOT EXISTS tutorial_orders (order_id TEXT PRIMARY KEY, sku TEXT, quantity INTEGER)")

  private val insertOrder = jdbc("insert order")
    .insertInto("tutorial_orders", Columns("order_id", "sku", "quantity"))
    .values("order_id" -> "#{orderId}", "sku" -> "#{sku}", "quantity" -> "#{quantity}")

  private val selectOrder = jdbc("select order")
    .queryP("SELECT sku, quantity FROM tutorial_orders WHERE order_id = {id}")
    .params("id" -> "#{orderId}")
    .check(
      simpleCheck(_.size == 1),
      allResults.transform(_.head("sku").toString).is("#{sku}"),
    )

  private val setup  = scenario("Setup").exec(createTable)
  private val orders = scenario("Orders").feed(OrderFeeder.orders).exec(insertOrder).exec(selectOrder)

  setUp(
    setup
      .inject(atOnceUsers(1))
      .andThen(orders.inject(rampUsers(getIntParam("users", 1)).during(10.seconds))),
  ).protocols(postgres)
    .assertions(global.failedRequests.count.is(0))
}
EOF
```

- `queryP` is a query with parameters: `{id}` in the SQL gets its value from `params`.
- `simpleCheck` is a condition on the rows: here, exactly one row.
- `allResults` gives us the rows for an ordinary Gatling check: the article number must be the one we inserted.

```bash
simulate OrdersJdbc
```

```text
> create table |    1 |    1 |    0
> insert order |    1 |    1 |    0
> select order |    1 |    1 |    0
Global: count of failed events is 0.0 : true (actual : 0.0)
```

Notice the new line `select order`. If a check does not hold, the request moves to the last column, and the verdict becomes `false`.

## 3. Add Users

`getIntParam("users", 1)` reads the number of users from the command line, so we change the load without touching the code. We send 50 users in 10 seconds:

```bash
simulate OrdersJdbc -Dusers=50
```

```text
> create table |    1 |    1 |    0
> insert order |   50 |   50 |    0
> select order |   50 |   50 |    0
Global: count of failed events is 0.0 : true (actual : 0.0)
```

Notice that the table is still created once: `andThen` starts the orders only after the setup has finished.

## What We Have Now

We have a simulation of our own that writes to PostgreSQL through a connection pool, reads every order back, and checks it.

In a real project we split such a file into protocols, requests, and scenarios, as in [Project Layout](../reference/project-layout.md). See [JDBC Protocol](../reference/jdbc.md) for the same plugin there, and the [documentation of `gatling-jdbc-plugin`](https://github.com/galax-io/gatling-jdbc-plugin) for everything it can do.
