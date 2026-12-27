# Tutorial: Find the Limit of a System

In this tutorial we will find out how many requests per second a service can take. We will raise the load until the service stops keeping up, choose a load it can live with, and see why another way of sending the same requests hides the problem. `gatling-picatinny` reads the size of the load from parameters, so we change it without touching the code.

We continue in `demo-repository`, which we prepared in [Set Up the Demo Project](setup.md): the systems are running and the project is compiled. The simulations run in the Galaxio runtime image; [your own image or `sbt`](setup.md#use-your-own-tools) works as well, with `-DbaseUrl=http://localhost:8082`.

The service is `catalog`, which tells whether a product is in stock. It needs 100 ms for an answer and works on a few requests at a time, like many services with a small pool of threads. A request above that waits in a queue.

## 1. Ask for One Product

First, the connection. We create `src/test/scala/org/galaxio/performance/limit/limit.scala`:

```scala
package org.galaxio.performance

import io.gatling.core.Predef._
import io.gatling.core.protocol.Protocol
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._

package object limit {

  val httpProtocol: Protocol = http
    .baseUrl(baseUrl)
    .acceptHeader("application/json")
    .disableFollowRedirect
}
```

Now the products. We create `src/test/scala/org/galaxio/performance/limit/feeders/ProductFeeder.scala`:

```scala
package org.galaxio.performance.limit.feeders

import io.gatling.core.feeder.Feeder
import org.galaxio.gatling.feeders.faker.Predef._
import org.galaxio.gatling.feeders.faker._

object ProductFeeder {
  val products: Feeder[Any] = GeneratedFeeder(
    "productId" -> Faker.number.int(1, 1000),
  )
}
```

The request. We create `src/test/scala/org/galaxio/performance/limit/cases/CatalogActions.scala`:

```scala
package org.galaxio.performance.limit.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import io.gatling.http.request.builder.HttpRequestBuilder

object CatalogActions {

  val getProduct: HttpRequestBuilder = http("Get product")
    .get("/products/#{productId}")
    .check(status.is(200))
    .check(jsonPath("$.id").is("#{productId}"))
}
```

The scenario. We create `src/test/scala/org/galaxio/performance/limit/scenarios/CatalogScenario.scala`:

```scala
package org.galaxio.performance.limit.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.limit.cases.CatalogActions
import org.galaxio.performance.limit.feeders.ProductFeeder

object CatalogScenario {
  def apply(): ScenarioBuilder = scenario("Visitor")
    .feed(ProductFeeder.products)
    .exec(CatalogActions.getProduct)
}
```

And the simulation. We create `src/test/scala/org/galaxio/performance/limit/Debug.scala`:

```scala
package org.galaxio.performance.limit

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.limit.scenarios.CatalogScenario

class Debug extends Simulation {

  setUp(
    CatalogScenario().inject(atOnceUsers(1)),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )
}
```

`Debug` sends one visitor, who asks for one product:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://catalog:8080 "Gatling/testOnly org.galaxio.performance.limit.Debug" && galaxio report gatling'
```

```text
> Get product |    1 |    1 |    0
[info] Simulation Debug successful.
requests    1 (1 ok, 0 failed)
```

## 2. Raise the Load Step by Step

We do not know the limit yet, so we go up a staircase: ten requests per second, then twenty, and so on.

We create `src/test/scala/org/galaxio/performance/limit/MaxPerformance.scala`:

```scala
package org.galaxio.performance.limit

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.limit.scenarios.CatalogScenario

class MaxPerformance extends Simulation {

  private val injector = Seq(
    incrementUsersPerSec(intensity / stagesNumber)
      .times(stagesNumber)
      .eachLevelLasting(stageDuration)
      .separatedByRampsLasting(rampDuration)
      .startingFrom(0),
  )

  Utility.banner(injector)

  setUp(
    CatalogScenario().inject(injector),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
}
```

`intensity` is the top of the staircase, `stagesNumber` the number of steps, `stageDuration` the length of a step, and `rampDuration` the way up to the next one. We go up to 80 requests per second in eight steps:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://catalog:8080 -Dintensity="80 rps" -DstagesNumber=8 -DstageDuration=5s -DrampDuration=1s "Gatling/testOnly org.galaxio.performance.limit.MaxPerformance" && galaxio report gatling'
```

```text
> Get product | 2120 | 2120 |    0
[info] Simulation MaxPerformance successful.
requests    2120 (2120 ok, 0 failed)
```

Every request succeeded, so the number of failures does not show the limit. The time does: in the report of `galaxio` the fastest answer took about 100 ms, and the slowest many seconds.

```text
response time, ms       min   mean    std    p50    p75    p95    p99    max
all                     103   4776   4794   3269   8450  14066  15060  15821
```

These numbers cover the whole staircase. To see on which step it happened, we open the HTML report, `index.html` in the newest directory of `target/gatling`, and compare two graphs, **Number of requests per second** and **Number of responses per second**. This is what they showed in our run:

| Step | Requests per second | Responses per second | Median time, ms |
| --- | --- | --- | --- |
| 1 | 10 | 10 | 105 |
| 2 | 20 | 20 | 108 |
| 3 | 30 | 30 | 106 |
| 4 | 40 | 40 | 200 |
| 5 | 50 | 40 | over 500, and growing |
| 6–8 | 60 to 80 | 40 | many seconds, and growing |

Notice the fifth step: the requests go up, and the responses stay at 40. This is the limit. From here on the service works as fast as it can, the queue gets longer every second, and so does the wait. On your computer the number may be a little different.

Notice also that the time gives a warning before the responses do: on the fourth step everything is still answered, but it already takes twice as long.

## 3. Stay Below the Limit

A service should not work at its limit: there is nothing left for a busy minute. We take three quarters of it, 30 requests per second, and check that the service keeps up with this load over time.

We create `src/test/scala/org/galaxio/performance/limit/Stability.scala`:

```scala
package org.galaxio.performance.limit

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.limit.scenarios.CatalogScenario

class Stability extends Simulation {

  private val injector = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )

  Utility.banner(injector)

  setUp(
    CatalogScenario().inject(injector),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
}
```

The load rises for 5 seconds to 30 requests per second and stays there:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://catalog:8080 -Dintensity="30 rps" -DrampDuration=5s -DstageDuration=20s "Gatling/testOnly org.galaxio.performance.limit.Stability" && galaxio report gatling'
```

```text
> Get product | 675 | 675 | 0
[info] Simulation Stability successful.
requests    675 (675 ok, 0 failed)
response time, ms       min   mean    std    p50    p75    p95    p99    max
all                     102    109     39    104    106    120    171    934
```

Notice the columns `p50` and `p95`: half of the visitors waited about 100 ms, and 95% of them not much longer. The queue is empty. We keep the test short here; for a real service we would let it run for an hour or more, because a memory leak or a full disk takes time to show.

## 4. See How a Fixed Number of Users Hides the Limit

So far new visitors came at a rate that we set, whether the service kept up or not. This is an *open* model, and visitors of a public site behave like this. In a *closed* model the number of users is fixed, and a new one starts only when another has finished.

We create `src/test/scala/org/galaxio/performance/limit/FixedUsers.scala`:

```scala
package org.galaxio.performance.limit

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.limit.scenarios.CatalogScenario

class FixedUsers extends Simulation {

  setUp(
    CatalogScenario().inject(
      constantConcurrentUsers(getIntParam("users")).during(stageDuration),
    ),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
}
```

We send 40 users, and they stay for 20 seconds:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://catalog:8080 -Dusers=40 -DstageDuration=20s "Gatling/testOnly org.galaxio.performance.limit.FixedUsers" && galaxio report gatling'
```

```text
> Get product | 828 | 828 | 0
[info] Simulation FixedUsers successful.
response time, ms       min   mean    std    p50    p75    p95    p99    max
all                     202    958    170    993   1024   1206   1355   1727
```

The line above the times shows about 40 requests per second: the service is at its limit again. But this time nothing grows. Everyone waits about a second from the beginning to the end, because 40 users share 40 answers per second. Users who wait send nothing new, so the test slows down together with the service, and the queue never gets longer than 40.

Which model is right depends on who sends the requests:

| Who sends the requests | Model | In Gatling |
| --- | --- | --- |
| visitors of a site, customers of an API: they come when they want | open | `rampUsersPerSec`, `constantUsersPerSec`, `incrementUsersPerSec` |
| a fixed group that waits for each answer: operators of a call centre, workers that read a queue | closed | `constantConcurrentUsers`, `rampConcurrentUsers`, `incrementConcurrentUsers` |

If we had tested a public site with 40 fixed users, we would have reported "one second, no errors" and missed that the site stops keeping up at 40 requests per second.

## What We Have Now

We know the limit of the service, the load it can live with, and how to choose between the two models. The finished code is in [`examples/tutorials/limit`](../../examples/tutorials/limit): we can compare it with ours.

To let the test decide by itself whether the time is acceptable, see [Set Requirements and Get a Verdict](requirements.md). To send the staircase to your own system, change `baseUrl`, `intensity`, and `stagesNumber`, see [Override Parameters at Runtime](../how-to/override-parameters.md).
