# Tutorial: Find the Maximum and Confirm Stability

In this tutorial we will answer three questions about a service: how much load it can take, whether that number is real, and whether the service can live with its everyday load. We will write the load once, in two injectors, and let requirements in the [OpenNFR](https://github.com/galax-io/opennfr) format decide instead of our eyes. `gatling-picatinny` reads the requirements and the size of the load.

We continue in `demo-repository`, which we prepared in [Set Up the Demo Project](setup.md): the systems are running and the project is compiled. The simulations run in the Galaxio runtime image; [your own image or `sbt`](setup.md#use-your-own-tools) works as well, with `-DbaseUrl=http://localhost:8082`.

The service is `catalog`, which tells whether a product is in stock. It needs 100 ms for an answer and works on a few requests at a time, like many services with a small pool of threads. A request above that waits in a queue.

These are the tests we will run:

| Test | Question | Load | We decide by |
| --- | --- | --- | --- |
| `Debug` | does the test itself work? | one user | no errors |
| maximum | where is the limit? | stairs up, past the limit | the last step that still meets the requirements |
| confirmation | is that number real? | steady, at the number we found | the requirements, as a gate |
| stability | can it live like this? | steady and long, at 70–80% of the maximum | the same gate, and times that do not grow |

## 1. Say What Is Good Enough

There is no maximum without requirements: a service that answers after ten seconds still answers. So we write them first. We create `src/test/resources/nfr/catalog.yaml`:

```yaml
apiVersion: opennfr.io/v1
kind: RequirementSet
metadata:
  name: catalog

spec:
  requirements:
    - name: catalog-under-load
      selector: {}
      criteria:
        - {displayName: enough answers, aggregation: rate, op: gte, threshold: 15, unit: "{request}/s"}
        - {displayName: almost no errors, bad: {error.type: "*"}, aggregation: rate, op: lt, threshold: 1, unit: "%"}
        - {displayName: fast for 95%, metric: loadtest.request.duration, aggregation: p95, op: lt, threshold: 250, unit: ms}
```

In words: the shop needs at least 15 answers per second, less than 1% of them may fail, and 95% must come within 250 ms.

## 2. Ask for One Product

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

## 3. Write the Load Once

All these tests need only two shapes of load: stairs and a steady one. We create `src/test/scala/org/galaxio/performance/limit/Injectors.scala`:

```scala
package org.galaxio.performance.limit

import io.gatling.core.Predef._
import io.gatling.core.controller.inject.open.OpenInjectionStep
import org.galaxio.gatling.config.SimulationConfig._

object Injectors {

  val stairs: Seq[OpenInjectionStep] = Seq(
    incrementUsersPerSec(intensity / stagesNumber)
      .times(stagesNumber)
      .eachLevelLasting(stageDuration)
      .separatedByRampsLasting(rampDuration)
      .startingFrom(0),
  )

  val steady: Seq[OpenInjectionStep] = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )
}
```

There is not a single number in it. They come from `src/test/resources/simulation.conf`, and a `-D` option replaces any of them:

| Parameter | In `stairs` | In `steady` |
| --- | --- | --- |
| `intensity` | the top of the stairs | the load |
| `stagesNumber` | how many steps | |
| `rampDuration` | the way up to the next step | the way up |
| `stageDuration` | the length of a step | how long the load stays |

The simulations now only choose an injector. We create `src/test/scala/org/galaxio/performance/limit/MaxPerformance.scala`:

```scala
package org.galaxio.performance.limit

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.limit.scenarios.CatalogScenario

class MaxPerformance extends Simulation {

  Utility.banner(Injectors.stairs)

  setUp(
    CatalogScenario().inject(Injectors.stairs),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
}
```

We create `src/test/scala/org/galaxio/performance/limit/Stability.scala`:

```scala
package org.galaxio.performance.limit

import io.gatling.core.Predef._
import org.galaxio.gatling.assertions.opennfr.OpenNfrAssertions
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.limit.scenarios.CatalogScenario

class Stability extends Simulation {

  Utility.banner(Injectors.steady)

  setUp(
    CatalogScenario().inject(Injectors.steady),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
    .assertions(OpenNfrAssertions.fromYaml("src/test/resources/nfr/catalog.yaml"))
}
```

`OpenNfrAssertions` turns our file into a gate: if one requirement is not met, the test fails. `MaxPerformance` has no gate, because it goes past the limit on purpose, and a verdict on all steps together would say nothing.

## 4. Find the Maximum

We go up to 80 requests per second in eight steps:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://catalog:8080 -Dintensity="80 rps" -DstagesNumber=8 -DstageDuration=5s -DrampDuration=1s "Gatling/testOnly org.galaxio.performance.limit.MaxPerformance" && galaxio report gatling'
```

```text
> Get product | 2120 | 2120 |    0
[info] Simulation MaxPerformance successful.
requests    2120 (2120 ok, 0 failed)
```

Not one request failed, so the errors do not show the limit. We look at every step. We open the HTML report, `index.html` in the newest directory of `target/gatling`, and read three graphs: the number of requests per second, the number of responses per second, and the response time percentiles. This is our run:

| Step | Requests per second | Responses per second | p95, ms | Requirements |
| --- | --- | --- | --- | --- |
| 1 | 10 | 10 | 110 | met |
| 2 | 20 | 20 | 130 | met |
| 3 | 30 | 30 | 130 | **met: our maximum** |
| 4 | 40 | 40 | 270 | too slow |
| 5 | 50 | 36 | 600 to 2200 | too slow, and the queue grows |
| 6–8 | 60 to 80 | 40 | up to 15,000 | the same, only worse |

We go down the table, and the maximum is the last step where all three hold:

1. there are as many responses as requests;
2. the share of errors is within the requirement;
3. the time is within the requirement.

Here it is 30 requests per second. Notice that step 4 still answers everything. By the number of answers alone we would have taken 40, a load at which every visitor already waits too long.

On another computer the numbers may be a little different. To find the maximum more exactly, we would repeat the stairs between 30 and 40 with smaller steps.

## 5. Confirm the Maximum

A step of five seconds may be luck. We hold the load that we have found, and now the gate decides:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://catalog:8080 -Dintensity="30 rps" -DrampDuration=2s -DstageDuration=20s "Gatling/testOnly org.galaxio.performance.limit.Stability" && galaxio report gatling'
```

```text
Global: mean requests per second is greater than or equal to 15.0 : true (actual : 27.39)
Global: percentage of failed events is less than 1.0 : true (actual : 0.0)
Global: 95th percentile of response time is less than 250.0 : true (actual : 113.0)
[info] Simulation Stability successful.
```

The number is confirmed. And would the gate notice if we had chosen too much? We try 50:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://catalog:8080 -Dintensity="50 rps" -DrampDuration=2s -DstageDuration=20s "Gatling/testOnly org.galaxio.performance.limit.Stability"'
```

```text
Global: mean requests per second is greater than or equal to 15.0 : true (actual : 38.89)
Global: percentage of failed events is less than 1.0 : true (actual : 0.0)
Global: 95th percentile of response time is less than 250.0 : false (actual : 4282.0)
[error] Simulation Stability failed.
```

```bash
echo $?
```

```text
1
```

Notice that only the time failed. The service gave *more* answers per second than before and made no errors, and everybody waited for seconds. This is why the gate needs all three requirements.

## 6. Check the Stability

Nobody runs a service at its maximum: a busy minute would be too much. We take about 75% of it, 22 requests per second:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://catalog:8080 -Dintensity="22 rps" -DrampDuration=2s -DstageDuration=30s "Gatling/testOnly org.galaxio.performance.limit.Stability" && galaxio report gatling'
```

```text
Global: mean requests per second is greater than or equal to 15.0 : true (actual : 20.67)
Global: percentage of failed events is less than 1.0 : true (actual : 0.0)
Global: 95th percentile of response time is less than 250.0 : true (actual : 112.0)
[info] Simulation Stability successful.
requests    682 (682 ok, 0 failed)
```

We keep it to half a minute here. For a real service this test takes hours, because a memory leak or a full disk needs time: we set `stageDuration` to `4h` and `testDuration`, which ends every test, to a little more.

After a long run the gate is not enough. It judges the whole run, and a slow last hour can hide behind three fast ones. So we look at the percentiles over time in the HTML report:

- **the lines stay level** from the beginning to the end: the service is stable;
- **the lines climb**, even below 250 ms: something fills up, and a longer run would fail.

## What We Have Now

We know the maximum of the service, we have confirmed it with a gate, and we have a test of its stability. All of it is two injectors and one file of requirements; the rest is parameters:

| Test | Simulation | `intensity` | `stageDuration` |
| --- | --- | --- | --- |
| maximum | `MaxPerformance` | clearly above what we expect | minutes per step |
| confirmation | `Stability` | the maximum we found | 10 to 30 minutes |
| stability | `Stability` | 70–80% of the maximum | hours |

The finished code is in [`examples/tutorials/limit`](../../examples/tutorials/limit): we can compare it with ours. To write requirements for single requests, see [Set Requirements and Get a Verdict](requirements.md). To run the confirmation on every change, see [Run a Load Test in CI](../how-to/run-in-ci.md).

Here new visitors came whether the service kept up or not, as they do on a public site. If a fixed number of users waits for each answer, like the operators of a call centre, use `constantConcurrentUsers` and `incrementConcurrentUsers` of Gatling in the injectors instead.
