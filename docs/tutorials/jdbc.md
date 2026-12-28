# Tutorial: Load-Test PostgreSQL with `gatling-jdbc-plugin`

In this tutorial we will write a load test that inserts orders into PostgreSQL, reads them back, and checks the rows.

We continue in `demo-repository`, which we prepared in [Set Up the Demo Project](setup.md): the systems are running and the project is compiled. The simulations run in the Galaxio runtime image; [your own image or `sbt`](setup.md#use-your-own-tools) works as well.

## 1. Insert an Order

We put the code where every Galaxio project keeps it: the connection in the package object, requests in `cases`, the flow in `scenarios`, and the simulations next to them.

First, the connection. We create `src/test/scala/org/galaxio/performance/jdbcorders/jdbcorders.scala`:

```scala
package org.galaxio.performance

import io.gatling.core.Predef._
import io.gatling.core.protocol.Protocol
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.jdbc.Predef._

import scala.concurrent.duration.DurationInt

package object jdbcorders {

  @scala.annotation.nowarn("cat=deprecation")
  val jdbcProtocol: Protocol = DB
    .url(getStringParam("dbUrl"))
    .username(getStringParam("dbUser"))
    .password(getStringParam("dbPassword"))
    .connectionTimeout(10.seconds)
    .maximumPoolSize(10)
    .protocolBuilder
}
```

`DB` describes the connection, and `maximumPoolSize` limits how many connections all users share. The address and the credentials come from `src/test/resources/simulation.conf`.

Newer releases of the plugin mark these calls as deprecated, and the project treats a warning as an error. `@scala.annotation.nowarn` keeps it building until the next major release replaces the calls.

Now the requests. We create `src/test/scala/org/galaxio/performance/jdbcorders/cases/JdbcActions.scala`:

```scala
package org.galaxio.performance.jdbcorders.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.jdbc.actions.actions.Columns

@scala.annotation.nowarn("cat=deprecation")
object JdbcActions {

  val createTable: ChainBuilder = exec(
    jdbc("JDBC create table")
      .rawSql(
        """CREATE TABLE IF NOT EXISTS tutorial_orders (
          |  order_id TEXT PRIMARY KEY,
          |  sku      TEXT NOT NULL,
          |  quantity INTEGER NOT NULL
          |)""".stripMargin,
      ),
  )

  val insertOrder: ChainBuilder = exec(
    jdbc("JDBC insert order")
      .insertInto("tutorial_orders", Columns("order_id", "sku", "quantity"))
      .values(
        "order_id" -> "#{orderId}",
        "sku"      -> "#{sku}",
        "quantity" -> "#{quantity}",
      ),
  )
}
```

`rawSql` sends a statement as it is. `insertInto` with `values` builds the `INSERT` and takes the values of each user: `#{orderId}` is different for everyone.

Then the scenario. We create `src/test/scala/org/galaxio/performance/jdbcorders/scenarios/JdbcScenario.scala`:

```scala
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
}
```

`OrderFeeder` is already in the project and gives every user a new order.

And the simulation. We create `src/test/scala/org/galaxio/performance/jdbcorders/Debug.scala`:

```scala
package org.galaxio.performance.jdbcorders

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.jdbcorders.scenarios.JdbcScenario

class Debug extends Simulation {

  setUp(
    JdbcScenario
      .setup()
      .inject(atOnceUsers(1))
      .andThen(JdbcScenario().inject(atOnceUsers(1))),
  ).protocols(jdbcProtocol)
    .maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )
}
```

`Debug` creates the table and then sends one order. We run it in the Galaxio image, and `galaxio` reads the result:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DdbUrl=jdbc:postgresql://postgres:5432/postgres "Gatling/testOnly org.galaxio.performance.jdbcorders.Debug" && galaxio report gatling'
```

Near the end of the output we find our requests, with the columns total, successful, and failed, then the verdict, and then the report of `galaxio`:

```text
> JDBC create table |    1 |    1 |    0
> JDBC insert order |    1 |    1 |    0
Global: count of failed events is less than or equal to 0.0 : true (actual : 0.0)
Global: count of successful events is greater than or equal to 1.0 : true (actual : 2.0)
[info] Simulation Debug successful.
requests    2 (2 ok, 0 failed)
```

Notice that the names in the report are the ones we gave to `jdbc(...)`.

## 2. Read It Back and Check It

An `INSERT` without an error does not tell us what is in the table. We add a query that reads the order.

We replace `src/test/scala/org/galaxio/performance/jdbcorders/cases/JdbcActions.scala`:

```scala
package org.galaxio.performance.jdbcorders.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.jdbc.Predef._
import org.galaxio.gatling.jdbc.actions.actions.Columns

@scala.annotation.nowarn("cat=deprecation")
object JdbcActions {

  val createTable: ChainBuilder = exec(
    jdbc("JDBC create table")
      .rawSql(
        """CREATE TABLE IF NOT EXISTS tutorial_orders (
          |  order_id TEXT PRIMARY KEY,
          |  sku      TEXT NOT NULL,
          |  quantity INTEGER NOT NULL
          |)""".stripMargin,
      ),
  )

  val insertOrder: ChainBuilder = exec(
    jdbc("JDBC insert order")
      .insertInto("tutorial_orders", Columns("order_id", "sku", "quantity"))
      .values(
        "order_id" -> "#{orderId}",
        "sku"      -> "#{sku}",
        "quantity" -> "#{quantity}",
      ),
  )

  val selectOrder: ChainBuilder = exec(
    jdbc("JDBC select order")
      .queryP("SELECT sku, quantity FROM tutorial_orders WHERE order_id = {id}")
      .params("id" -> "#{orderId}")
      .check(
        simpleCheck(_.size == 1),
        allResults.transform(_.head("sku").toString).is("#{sku}"),
      ),
  )
}
```

The new part is `selectOrder`. `queryP` is a query with parameters: `{id}` gets its value from `params`. `simpleCheck` is a condition on the rows, here exactly one, and `allResults` gives the rows to an ordinary Gatling check: the article number must be the one we inserted.

We add the request to the scenario and replace `src/test/scala/org/galaxio/performance/jdbcorders/scenarios/JdbcScenario.scala`:

```scala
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
```

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DdbUrl=jdbc:postgresql://postgres:5432/postgres "Gatling/testOnly org.galaxio.performance.jdbcorders.Debug" && galaxio report gatling'
```

```text
> JDBC create table |    1 |    1 |    0
> JDBC insert order |    1 |    1 |    0
> JDBC select order |    1 |    1 |    0
Global: count of failed events is less than or equal to 0.0 : true (actual : 0.0)
Global: count of successful events is greater than or equal to 1.0 : true (actual : 3.0)
[info] Simulation Debug successful.
requests    3 (3 ok, 0 failed)
```

Notice the new line `JDBC select order`. If a check does not hold, the request moves to the last column, and `Debug` fails.

## 3. Put It Under Load

`Debug` sends one user. For a load we write a second simulation, and the connection, the requests, and the scenario stay as they are.

We create `src/test/scala/org/galaxio/performance/jdbcorders/Stability.scala`:

```scala
package org.galaxio.performance.jdbcorders

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.jdbcorders.scenarios.JdbcScenario

class Stability extends Simulation {

  private val injector = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )

  Utility.banner(injector)

  setUp(
    JdbcScenario
      .setup()
      .inject(atOnceUsers(1))
      .andThen(JdbcScenario().inject(injector)),
  ).protocols(jdbcProtocol)
    .maxDuration(testDuration)
}
```

`intensity`, `rampDuration`, `stageDuration`, and `testDuration` come from `src/test/resources/simulation.conf`: the number of new users grows for 15 seconds to 60 per minute and stays there for 30 seconds. `Utility.banner` prints this plan at the start.

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DdbUrl=jdbc:postgresql://postgres:5432/postgres "Gatling/testOnly org.galaxio.performance.jdbcorders.Stability" && galaxio report gatling'
```

```text
> JDBC create table |    1 |    1 |    0
> JDBC insert order |   37 |   37 |    0
> JDBC select order |   37 |   37 |    0
[info] Simulation Stability successful.
requests    75 (75 ok, 0 failed)
```

Notice that the table is still created once: `andThen` starts the orders only after the setup has finished.

## What We Have Now

We have a load test of our own that writes to PostgreSQL through a connection pool, reads every order back, and checks it. The finished code is in [`examples/tutorials/jdbc`](../../examples/tutorials/jdbc): we can compare it with ours.

For transactions, procedures, large answers, and timeouts, see [How to Load-Test Typical Database Operations](../how-to/jdbc-operations.md).

To send the load to your own system, see [Override Parameters at Runtime](../how-to/override-parameters.md). The demo project uses the same plugin in [JDBC Protocol](../reference/jdbc.md), and the [documentation of `gatling-jdbc-plugin`](https://github.com/galax-io/gatling-jdbc-plugin) describes everything it can do.
