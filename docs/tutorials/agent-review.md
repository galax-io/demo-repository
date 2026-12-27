# Tutorial: Review a Load Test with an AI Agent

In this tutorial we will get a load test that is green and still wrong. We will let an AI agent with the plugin `galaxio-gatling` review it, compare its findings with the mistakes that we know are there, and check one of them by a run.

We continue where [Create a Project and Get Your First Report](first-report.md) ended: `galaxio` is installed, and our terminal is in `perf-tests`.

## Before We Start

We need everything from the first lesson, and also `git` and [Claude Code](https://code.claude.com/docs/en/setup), where we are signed in. The plugin works in Codex and Cursor as well; how to install it there is in the [`README` of the Galaxio plugins](https://github.com/galax-io/ai-plugins#install).

## 1. Get the Test of a Colleague

A colleague has written a test for new orders. We create its files.

We create `src/test/resources/customers.csv`:

```csv
customerId
customer-1001
customer-1002
customer-1003
customer-1004
customer-1005
```

We create `src/test/scala/org/galaxio/performance/myservice/cases/OrderActions.scala`:

```scala
package org.galaxio.performance.myservice.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._

object OrderActions {

  val placeOrder = http("Place order")
    .post("/anything/orders")
    .basicAuth("shop-admin", "admin-password")
    .body(StringBody("""{"customerId": "#{customerId}", "sku": "COFFEE-250"}"""))
    .check(status.is(200))
}
```

We create `src/test/scala/org/galaxio/performance/myservice/scenarios/OrderScenario.scala`:

```scala
package org.galaxio.performance.myservice.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.myservice.cases.OrderActions

object OrderScenario {

  private val customers = csv("customers.csv").queue

  def apply(): ScenarioBuilder = scenario("Order")
    .feed(customers)
    .exec { session =>
      Thread.sleep(500)
      session
    }
    .exec(OrderActions.placeOrder)
}
```

We replace `src/test/scala/org/galaxio/performance/myservice/Debug.scala`:

```scala
package org.galaxio.performance.myservice

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.myservice.scenarios._

class Debug extends Simulation {

  setUp(
    OrderScenario().inject(atOnceUsers(1)),
  ).protocols(
    httpProtocol,
  ).maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )

}
```

We replace `src/test/scala/org/galaxio/performance/myservice/Stability.scala`:

```scala
package org.galaxio.performance.myservice

import io.gatling.core.Predef._
import org.galaxio.performance.myservice.scenarios._

import scala.concurrent.duration.DurationInt

class Stability extends Simulation {

  setUp(
    OrderScenario().inject(constantUsersPerSec(2) during 20.seconds),
  ).protocols(
    httpProtocol,
  )

}
```

We start the service from the first lesson, and run the test:

```bash
docker network create perf-tests
docker run -d --name orders-api --network perf-tests mccutchen/go-httpbin:2.22.1
chmod -R a+rwX .
docker run --rm --network perf-tests \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.11.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://orders-api:8080 "Gatling/testOnly org.galaxio.performance.myservice.Debug"'
```

```text
> Place order | 1 | 1 | 0
Global: count of failed events is less than or equal to 0.0 : true (actual : 0.0)
Global: count of successful events is greater than or equal to 1.0 : true (actual : 1.0)
[info] Simulation Debug successful.
```

It is green. Should we take it? There are five mistakes in it. Try to find them before you read on.

We commit the test as it is, so that later we see what the agent changed:

```bash
git init -b main
git add .
git commit -m "Test of new orders"
```

## 2. Install the Plugin

```bash
claude plugin marketplace add galax-io/ai-plugins
claude plugin install galaxio-gatling@galaxio
```

If the plugin was installed before, `claude plugin marketplace update galaxio` and `claude plugin update galaxio-gatling@galaxio` bring it up to date.

## 3. Ask for a Review

We start Claude Code in the directory of the project:

```bash
claude
```

We send it this message:

```text
Review the load test in src/test as a Galaxio Gatling expert: OrderActions, OrderScenario, Debug, Stability,
and customers.csv. For each problem name the file and the line, say what goes wrong when the test runs under load,
and how to fix it. Put the most serious problem first. Do not change any file.
```

Notice two things in it. We ask what goes *wrong*, so that a matter of taste does not look like a mistake. And the agent only reads: first we decide what is true, then somebody changes the code.

## 4. Compare the Findings

The words and the order differ from one review to the next. These are the mistakes that we put in:

| Mistake | Where | What goes wrong |
| --- | --- | --- |
| The answer is not checked | `OrderActions` | an error page with the status 200 counts as an order |
| A password in the code | `OrderActions` | everybody with access to the repository knows it |
| `queue` with five customers | `OrderScenario` | the sixth customer stops the whole test |
| `Thread.sleep` | `OrderScenario` | it stops a thread of Gatling that many users share, so the test measures itself; `pause` stops only one user |
| The load is written in the code, and there is no `maxDuration` | `Stability` | another load means another version of the code, and nothing ends a run that hangs |

The agent may have found more. Then we ask the same question of every finding: what goes wrong? If there is no answer, it is a matter of taste.

If it has missed one, that is worth knowing too: a review by an agent does not replace ours.

## 5. Check a Finding by a Run

"The sixth customer stops the test" is easy to check. We leave Claude Code with `/exit` and run `Stability`:

```bash
docker run --rm --network perf-tests \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.11.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://orders-api:8080 "Gatling/testOnly org.galaxio.performance.myservice.Stability"'
```

```text
[error] Simulation Stability failed.
```

Above this line we read `Feeder csv(customers.csv) is now empty, stopping engine`. The finding is true, and `Debug` with its single user could not show it.

## 6. Let the Agent Fix It

We go back to the same conversation:

```bash
claude --continue
```

```text
Fix the five problems from this list, and nothing else:
1. Check that the answer holds the customerId and the sku that we sent.
2. Read the user and the password from the environment variables SHOP_USER and SHOP_PASSWORD through simulation.conf,
   without default values.
3. Give the customers out again from the beginning when the file ends.
4. Replace Thread.sleep with a pause.
5. Take the load of Stability from SimulationConfig, and add maxDuration.
```

We give the agent *our* list, not "fix everything": what we did not agree with stays as it is. When it has finished, we leave with `/exit` and read the changes:

```bash
git diff
```

Now both simulations must pass. We run `Stability`, which failed before, with the password from the environment:

```bash
export SHOP_USER=load-test SHOP_PASSWORD=password-of-the-load-test
docker run --rm --network perf-tests -e SHOP_USER -e SHOP_PASSWORD \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.11.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://orders-api:8080 -Dintensity="2 rps" -DstageDuration="20 seconds" -DtestDuration="1 minute" "Gatling/testOnly org.galaxio.performance.myservice.Stability" && galaxio report gatling'
```

In the report we look for `0 failed`, and then the test is ready:

```bash
git add .
git commit -m "Fix the test of new orders"
```

The old password stays in the history of the repository. In a real project we would change it in the shop as well.

## 7. Clean Up

```bash
docker rm -f orders-api
docker network rm perf-tests
```

## What We Have Now

We have seen that a green test can be wrong, and we have a way to review one: the agent finds, we decide, a run proves. The same message works for your own test.

To let an agent write a new scenario, see [Add a Scenario with an AI Agent](agent.md). More about data that runs out is in [Feeders](../reference/feeders.md).
