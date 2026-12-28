# Tutorial: Read the Numbers of a Report

In this tutorial we will load a shop where every tenth order is slow, and find these orders in the report. We will see why the average hides them, and how `galaxio report gatling` answers the questions "how long do people wait?" and "how many of them wait too long?".

We continue in `demo-repository`, which we prepared in [Set Up the Demo Project](setup.md): the systems are running and the project is compiled. The simulations run in the Galaxio runtime image; [your own image or `sbt`](setup.md#use-your-own-tools) works as well. The shop is played by `httpbin`, which can answer at once or after a delay.

## 1. Load a Shop with Slow Orders

First, the connection. We create `src/test/scala/org/galaxio/performance/numbers/numbers.scala`:

```scala
package org.galaxio.performance

import io.gatling.core.Predef._
import io.gatling.core.protocol.Protocol
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._

package object numbers {

  val httpProtocol: Protocol = http
    .baseUrl(baseUrl)
    .acceptHeader("application/json")
    .disableFollowRedirect
}
```

Nine orders are small, and the tenth is so large that the shop needs a second for it. We create `src/test/scala/org/galaxio/performance/numbers/feeders/OrderPathFeeder.scala`:

```scala
package org.galaxio.performance.numbers.feeders

import io.gatling.core.Predef._
import io.gatling.core.feeder.FeederBuilder

object OrderPathFeeder {
  private val small = Map("orderPath" -> "/get")
  private val large = Map("orderPath" -> "/delay/1")

  val orders: FeederBuilder = (Vector.fill(9)(small) :+ large).circular
}
```

The request. We create `src/test/scala/org/galaxio/performance/numbers/cases/OrderActions.scala`:

```scala
package org.galaxio.performance.numbers.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import io.gatling.http.request.builder.HttpRequestBuilder

object OrderActions {

  val openOrder: HttpRequestBuilder = http("Open order")
    .get("#{orderPath}")
    .check(status.is(200))
    .check(jsonPath("$.url").exists)
}
```

The scenario. We create `src/test/scala/org/galaxio/performance/numbers/scenarios/OrderScenario.scala`:

```scala
package org.galaxio.performance.numbers.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.numbers.cases.OrderActions
import org.galaxio.performance.numbers.feeders.OrderPathFeeder

object OrderScenario {
  def apply(): ScenarioBuilder = scenario("Customer")
    .feed(OrderPathFeeder.orders)
    .exec(OrderActions.openOrder)
}
```

And the simulation. We create `src/test/scala/org/galaxio/performance/numbers/Stability.scala`:

```scala
package org.galaxio.performance.numbers

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.numbers.scenarios.OrderScenario

class Stability extends Simulation {

  setUp(
    OrderScenario().inject(constantUsersPerSec(intensity) during stageDuration),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
}
```

We send ten customers per second for 20 seconds, 200 in all:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://httpbin:8080 -Dintensity="10 rps" -DstageDuration=20s "Gatling/testOnly org.galaxio.performance.numbers.Stability"'
```

```text
> Open order | 200 | 200 | 0
[info] Simulation Stability successful.
```

## 2. Do Not Trust the Average

```bash
docker compose run --rm runner 'galaxio report gatling'
```

This is the part with the times:

```text
response time, ms       min   mean    std    p50    p75    p95    p99    max
all                       1    109    301      3      5   1004   1007   1015
```

We read the line `all` from left to right:

| Column | What it says about our shop |
| --- | --- |
| `mean` | the average, about 100 ms |
| `p50` | half of the customers waited no longer than this: a few milliseconds |
| `p75` | three of four waited no longer than this: still a few milliseconds |
| `p95` | 95% waited no longer than this: a whole second |

Notice the average: *nobody* waited 100 ms. Nine of ten customers got their answer almost at once, and one waited a second. The average mixes them into a number that is true for no one, and it sounds fine. The percentiles show both groups.

## 3. Ask for Other Percentiles

Between `p75` and `p95` the time jumps. Where exactly? We name the percentiles ourselves:

```bash
docker compose run --rm runner 'galaxio report gatling --percentiles 50,85,95,99.9'
```

```text
response time, ms       min   mean    std    p50    p85    p95  p99.9    max
all                       1    109    301      3      7   1004   1014   1015
```

Notice `p85`: 85% of the customers are still fast. So fewer than 15% of all are slow, and more than 5%.

We did not run the test again: `galaxio` reads the log of the last run as often as we like.

## 4. Count Who Waited Too Long

People do not ask for percentiles. They ask: how many customers waited longer than half a second? The bars at the end of the report answer this, and we choose their limits:

```bash
docker compose run --rm runner 'galaxio report gatling --bounds 500,1500'
```

```text
██████████████████░░     90 %   180  ok under 500 ms
██░░░░░░░░░░░░░░░░░░     10 %    20  ok 500 to 1500 ms
░░░░░░░░░░░░░░░░░░░░      0 %     0  ok 1500 ms and over
░░░░░░░░░░░░░░░░░░░░      0 %     0  failed
```

Here they are: 20 customers of 200, 10%. This is a sentence for everybody: "one order in ten takes longer than half a second".

## What We Have Now

We can read a report: the percentiles show how long people wait, the bars show how many wait too long, and we do not decide by the average. The finished code is in [`examples/tutorials/read-report`](../../examples/tutorials/read-report): we can compare it with ours.

To turn such a sentence into a rule that the test checks by itself, see [Set Requirements and Get a Verdict](requirements.md). To find out which requests are slow, open the HTML report, see [Read Simulation Results](../how-to/read-results.md).
