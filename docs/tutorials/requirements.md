# Tutorial: Set Requirements and Get a Verdict

In this tutorial we will write down what we require of the shop, let the load test judge itself by it, and then slow the shop down to see the test fail. The requirements are a file in the [OpenNFR](https://github.com/galax-io/opennfr) format, and `gatling-picatinny` turns it into Gatling assertions.

We continue where [Simulate a Realistic Checkout with `gatling-picatinny`](checkout.md) ended: the package `checkout` is in `demo-repository`, and the systems are running. The simulations run in the Galaxio runtime image; [your own image or `sbt`](setup.md#use-your-own-tools) works as well.

## 1. Write the Requirements

We create `src/test/resources/nfr/shop.yaml`:

```yaml
apiVersion: opennfr.io/v1
kind: RequirementSet
metadata:
  name: shop

spec:
  requirements:
    - name: whole-run
      selector: {}
      criteria:
        - {displayName: enough requests, aggregation: count, op: gte, threshold: 50, unit: "{request}"}
        - {displayName: almost no errors, bad: {error.type: "*"}, aggregation: rate, op: lt, threshold: 1, unit: "%"}

    - name: place-order
      selector:
        loadtest.request.name: Place order
      criteria:
        - {displayName: fast for 99%, metric: loadtest.request.duration, aggregation: p99, op: lt, threshold: 500, unit: ms}

    - name: home-page
      selector:
        loadtest.request.name: Home page
      criteria:
        - {displayName: fast for 95%, metric: loadtest.request.duration, aggregation: p95, op: lt, threshold: 200, unit: ms}
```

The file holds four requirements that a person can read as well:

| Where | Requirement |
| --- | --- |
| the whole run | at least 50 requests were sent |
| the whole run | less than 1% of them failed |
| `Place order` | 99% of the orders took less than 500 ms |
| `Home page` | 95% of the visits took less than 200 ms |

The first one matters more than it seems: a run that sent nothing has no slow requests either.

Notice that the order and the home page have limits of their own. People wait for an order, but they leave a slow home page. One limit for all requests would be too strict for the first or too loose for the second.

We set no requirement on the time of the transaction `Checkout`, because of the [known defect](checkout.md#3-mix-customers-with-visitors) in Picatinny `1.32.1`.

OpenNFR `0.20.0` also lets a file state a condition of the whole run once, in `spec.guards`. Picatinny `1.32.1` does not read it and says nothing, so a run stays green although the condition was never checked (see [OpenNFR on Gatling](https://github.com/galax-io/opennfr/blob/main/docs/reference/gatling.md)). With `1.32.1`, we write such a condition into `guards` of a requirement with `selector: {}`, here `whole-run`, next to its `criteria`.

## 2. Let the Test Judge Itself

We connect the file to the simulation. We replace `src/test/scala/org/galaxio/performance/checkout/Stability.scala`:

```scala
package org.galaxio.performance.checkout

import io.gatling.core.Predef._
import org.galaxio.gatling.assertions.opennfr.OpenNfrAssertions
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.profile.ProfileBuilderNew
import org.galaxio.gatling.transactions.Predef._
import org.galaxio.gatling.utils.IntensityConverter.getIntensityFromString
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.checkout.scenarios.CheckoutScenario

class Stability extends SimulationWithTransactions {

  private def injector(usersPerSecond: Double) = Seq(
    rampUsersPerSec(0) to usersPerSecond during rampDuration,
    constantUsersPerSec(usersPerSecond) during stageDuration,
  )

  private val visitors = ProfileBuilderNew
    .buildFromYaml("src/test/resources/profiles/shop.yaml")
    .selectProfile("visitors")
    .toRandomScenario

  private val checkoutIntensity = getIntensityFromString(getStringParam("checkoutIntensity"))

  Utility.banner(injector(intensity))

  setUp(
    visitors.inject(injector(intensity)),
    CheckoutScenario().inject(injector(checkoutIntensity)),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
    .assertions(OpenNfrAssertions.fromYaml("src/test/resources/nfr/shop.yaml"))
}
```

The only new line is `.assertions(...)`. We run the test:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://httpbin:8080 "Gatling/testOnly org.galaxio.performance.checkout.Stability" && galaxio report gatling'
```

Before the report of `galaxio` we find a line for each requirement:

```text
Global: count of all events is greater than or equal to 50.0 : true (actual : 85.0)
Global: percentage of failed events is less than 1.0 : true (actual : 0.0)
Place order: 99th percentile of response time is less than 500.0 : true (actual : 3.0)
Home page: 95th percentile of response time is less than 200.0 : true (actual : 4.0)
[info] Simulation Stability successful.
```

Notice the word `true` and the value after `actual` in each line: this is our verdict.

## 3. Slow the Shop Down

What if orders become slow? `httpbin` has an address that answers after a delay, `/delay/2`. We make the address of the order a parameter.

We replace `src/test/scala/org/galaxio/performance/checkout/cases/CheckoutActions.scala`:

```scala
package org.galaxio.performance.checkout.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.templates.HttpBodyExt._
import org.galaxio.gatling.templates.Syntax._
import org.galaxio.gatling.utils.jwt._

import scala.concurrent.duration.DurationInt

object CheckoutActions {

  private val customerToken = jwt("HS256", getStringParam("jwtSecret")).defaultHeader
    .claims(
      ClaimsBuilder()
        .issuer("demo-repository")
        .subject("#{email}")
        .expiresIn(5.minutes)
        .issuedAtNow,
    )

  val signIn: ChainBuilder = exec(_.setJwtAsBearer(customerToken))
    .exec(
      http("Sign in")
        .get("/bearer")
        .header("Authorization", "#{Authorization}")
        .check(status.is(200))
        .check(jsonPath("$.authenticated").is("true")),
    )

  val placeOrder: ChainBuilder = exec(
    http("Place order")
      .post(getStringParam("orderPath", "/anything/orders"))
      .header("Authorization", "#{Authorization}")
      .jsonBody(
        "orderId" ~ "orderId",
        "sku" ~ "sku",
        "customer" - (
          "name" ~ "fullName",
          "email" ~ "email",
        ),
      )
      .check(status.is(200))
      .check(jsonPath("$.json.orderId").is("#{orderId}"))
      .check(jsonPath("$.json.sku").is("#{sku}"))
      .check(jsonPath("$.json.customer.name").is("#{fullName}"))
      .check(jsonPath("$.json.customer.email").is("#{email}")),
  )

  val payForOrder: ChainBuilder = exec(
    http("Pay for order")
      .post("/anything/payments")
      .header("Authorization", "#{Authorization}")
      .body(StringBody("""{"orderId": "#{orderId}", "amount": "#{amount}"}"""))
      .check(status.is(200))
      .check(jsonPath("$.json.orderId").is("#{orderId}"))
      .check(jsonPath("$.json.amount").is("#{amount}")),
  )
}
```

Without the parameter nothing changes. With it, every order waits for two seconds:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://httpbin:8080 -DorderPath=/delay/2 "Gatling/testOnly org.galaxio.performance.checkout.Stability"'
```

This time one requirement is not met:

```text
Global: count of all events is greater than or equal to 50.0 : true (actual : 85.0)
Global: percentage of failed events is less than 1.0 : true (actual : 0.0)
Place order: 99th percentile of response time is less than 500.0 : false (actual : 2003.0)
Home page: 95th percentile of response time is less than 200.0 : true (actual : 4.0)
[error] Simulation Stability failed.
```

Notice that no request failed: every order was accepted, and it was still too slow. The home page keeps its limit, so the whole shop is not slow, only the orders are. The command itself also reports the verdict, with an exit code that is not zero:

```bash
echo $?
```

```text
1
```

This is how a CI system learns that the test did not pass.

## 4. Find Out What Went Wrong

A test can fail for another reason. The address `/status/500` answers every order with an error:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://httpbin:8080 -DorderPath=/status/500 "Gatling/testOnly org.galaxio.performance.checkout.Stability"'
```

```text
> Place order   |   12 |    0 |   12
> status.find.is(200), but actually found 500 12 (50%)
Global: count of all events is greater than or equal to 50.0 : true (actual : 85.0)
Global: percentage of failed events is less than 1.0 : false (actual : 28.235294117647058)
Place order: 99th percentile of response time is less than 500.0 : true (actual : 6.0)
Home page: 95th percentile of response time is less than 200.0 : true (actual : 12.0)
[error] Simulation Stability failed.
```

```bash
echo $?
```

```text
1
```

Now the orders are *fast*, and all of them failed: an error often comes faster than an answer. This is why we need both requirements, the one on time and the one on errors.

The lines with `false` tell us where to look:

| Not met | What it means | Where to look next |
| --- | --- | --- |
| time, and there are no errors | the system works, but too slowly | the request named in the line; then its page in the HTML report, to see when the time began to grow |
| share of failed requests | the system answers with errors, or not in time | the part `---- Errors` of the output, which counts each reason; in our run it is `actually found 500` |
| number of requests | the test did not send what it should | the address, the load, and the first lines with errors: the system may not have been reached at all |

## What We Have Now

We have requirements in a file of their own, and a load test that passes or fails by them. The finished code is in [`examples/tutorials/requirements`](../../examples/tutorials/requirements): we can compare it with ours.

To change a requirement, we edit `shop.yaml` and leave the code alone. What the format can express is described in the [OpenNFR guide of `gatling-picatinny`](https://github.com/galax-io/gatling-picatinny/blob/v1.32.1/docs/how-to/enforce-nfr-assertions-with-opennfr.md); it is still experimental there. Plain Gatling assertions work as well, see [Assertions](../reference/assertions.md).
