# Tutorial: Simulate a Realistic Checkout with `gatling-picatinny`

In this tutorial we will write a load test of a shop: some visitors only browse, and some sign in, order, and pay. `gatling-picatinny` gives us the customers, their tokens, the request bodies, the transaction, and the load profile.

We continue in `demo-repository`, which we prepared in [Set Up the Demo Project](setup.md): the systems are running and the project is compiled. The simulations run in the Galaxio runtime image; [your own image or `sbt`](setup.md#use-your-own-tools) works as well. The shop is played by `httpbin`: it accepts any request and sends it back, so we can check what we sent.

## 1. Send a Customer with an Order

We put the code where every Galaxio project keeps it: the connection in the package object, data in `feeders`, requests in `cases`, the flow in `scenarios`, and the simulations next to them.

First, the connection. We create `src/test/scala/org/galaxio/performance/checkout/checkout.scala`:

```scala
package org.galaxio.performance

import io.gatling.core.Predef._
import io.gatling.core.protocol.Protocol
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._

package object checkout {

  val httpProtocol: Protocol = http
    .baseUrl(baseUrl)
    .acceptHeader("application/json")
    .contentTypeHeader("application/json")
    .disableFollowRedirect
}
```

`SimulationConfig` reads `baseUrl` and all other parameters from `src/test/resources/simulation.conf`, and a `-D` option replaces any of them.

Now the customers. We create `src/test/scala/org/galaxio/performance/checkout/feeders/CustomerFeeder.scala`:

```scala
package org.galaxio.performance.checkout.feeders

import io.gatling.core.feeder.Feeder
import org.galaxio.gatling.feeders.faker.Predef._
import org.galaxio.gatling.feeders.faker._

object CustomerFeeder {

  val customers: Feeder[Any] = GeneratedFeeder(
    "orderId"  -> Faker.uuid.string,
    "sku"      -> Faker.commerce.sku("sku"),
    "fullName" -> Faker.person.fullName(),
    "email"    -> Faker.internet.email(),
    "amount"   -> Faker.finance.amount(BigDecimal(10), BigDecimal(500)),
  )
}
```

`GeneratedFeeder` makes a new customer for every user, and `Faker` invents values that look real:

| Field | Example |
| --- | --- |
| `orderId` | `00ef190c-f1e3-45c2-b668-5256560b380c` |
| `sku` | `sku-Ocfgh7gvk1` |
| `fullName` | `Robert Smirnov` |
| `email` | `gabriel.garcia.4Y83hr@example.com` |
| `amount` | `95.80` |

Then the requests. We create `src/test/scala/org/galaxio/performance/checkout/cases/CheckoutActions.scala`:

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
      .post("/anything/orders")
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
}
```

Two parts come from Picatinny. `jwt` describes a signed token, and `setJwtAsBearer` signs one for each customer and keeps it in the session under the name `Authorization`. The request sends it with its own line, `.header("Authorization", "#{Authorization}")`. `jsonBody` builds the body: `~` takes a value from the session, and `-` opens a nested object.

The scenario. We create `src/test/scala/org/galaxio/performance/checkout/scenarios/CheckoutScenario.scala`:

```scala
package org.galaxio.performance.checkout.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.checkout.cases.CheckoutActions
import org.galaxio.performance.checkout.feeders.CustomerFeeder

object CheckoutScenario {
  def apply(): ScenarioBuilder = scenario("Customer")
    .feed(CustomerFeeder.customers)
    .exec(CheckoutActions.signIn)
    .exec(CheckoutActions.placeOrder)
}
```

And the simulation. We create `src/test/scala/org/galaxio/performance/checkout/Debug.scala`:

```scala
package org.galaxio.performance.checkout

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.checkout.scenarios.CheckoutScenario

class Debug extends Simulation {

  setUp(
    CheckoutScenario().inject(atOnceUsers(1)),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )
}
```

`Debug` sends one customer. We run it in the Galaxio image, and `galaxio` reads the result:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://httpbin:8080 "Gatling/testOnly org.galaxio.performance.checkout.Debug" && galaxio report gatling'
```

Near the end of the output we find our requests, with the columns total, successful, and failed, then the verdict, and then the report of `galaxio`:

```text
> Sign in     |    1 |    1 |    0
> Place order |    1 |    1 |    0
Global: count of failed events is less than or equal to 0.0 : true (actual : 0.0)
Global: count of successful events is greater than or equal to 1.0 : true (actual : 2.0)
[info] Simulation Debug successful.
requests    2 (2 ok, 0 failed)
```

Notice that the checks passed: the shop received the name, the e-mail, and the article number that `Faker` invented.

## 2. Measure the Checkout as a Whole

A customer does not see single requests. They see how long it takes to order and pay, with the time they need to enter the card. We add the payment and measure both as one transaction.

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
      .post("/anything/orders")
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

The transaction goes into the scenario. We replace `src/test/scala/org/galaxio/performance/checkout/scenarios/CheckoutScenario.scala`:

```scala
package org.galaxio.performance.checkout.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.transactions.Predef._
import org.galaxio.performance.checkout.cases.CheckoutActions
import org.galaxio.performance.checkout.feeders.CustomerFeeder

object CheckoutScenario {
  def apply(): ScenarioBuilder = scenario("Customer")
    .feed(CustomerFeeder.customers)
    .exec(CheckoutActions.signIn)
    .exitHereIfFailed
    .startTransaction("Checkout")
    .exec(CheckoutActions.placeOrder)
    .pause(getDurationParam("pacing"))
    .exec(CheckoutActions.payForOrder)
    .endTransaction("Checkout")
}
```

`startTransaction` and `endTransaction` mark the beginning and the end, and the parameter `pacing` is a pause of one second. A customer who could not sign in leaves before the transaction.

Transactions work in a `SimulationWithTransactions`. We replace `src/test/scala/org/galaxio/performance/checkout/Debug.scala`:

```scala
package org.galaxio.performance.checkout

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.transactions.Predef._
import org.galaxio.performance.checkout.scenarios.CheckoutScenario

class Debug extends SimulationWithTransactions {

  setUp(
    CheckoutScenario().inject(atOnceUsers(1)),
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )
}
```

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://httpbin:8080 "Gatling/testOnly org.galaxio.performance.checkout.Debug" && galaxio report gatling'
```

```text
> Sign in       |    1 |    1 |    0
> Place order   |    1 |    1 |    0
> Pay for order |    1 |    1 |    0
> Checkout      |    1 |    1 |    0
Global: count of failed events is less than or equal to 0.0 : true (actual : 0.0)
Global: count of successful events is greater than or equal to 1.0 : true (actual : 4.0)
[info] Simulation Debug successful.
requests    4 (4 ok, 0 failed)
```

Notice the new line `Checkout`: the transaction stands in the report like a request of its own. In the report of `galaxio`, the slowest value in the column `max` is a little over 1000 ms. That is our transaction, because it includes the pause.

## 3. Mix Customers with Visitors

Most people in a shop only look around. We describe them without code, in a load profile.

We create `src/test/resources/profiles/shop.yaml`:

```yaml
apiVersion: galaxio.org/v1alpha1
kind: PerformanceTestProfiles
metadata:
  name: shop
  description: What visitors of the shop do
spec:
  profiles:
    - name: visitors
      period: any day
      protocol: http
      profile:
        - request: Home page
          intensity: 500 rph
          params:
            method: GET
            path: /get?page=home
        - request: Search
          intensity: 300 rph
          params:
            method: GET
            path: /get?page=search
        - request: Product page
          intensity: 200 rph
          params:
            method: GET
            path: /get?page=product
```

The intensities become shares: half of the visitors open the home page, 30% search, and 20% look at a product.

Now both groups go into one simulation. We create `src/test/scala/org/galaxio/performance/checkout/Stability.scala`:

```scala
package org.galaxio.performance.checkout

import io.gatling.core.Predef._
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
}
```

`ProfileBuilderNew` turns the profile into a scenario. `intensity` says how many visitors come, 60 per minute, and `checkoutIntensity` how many customers, 20 per minute. Both grow for 15 seconds and stay there for 30.

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://httpbin:8080 "Gatling/testOnly org.galaxio.performance.checkout.Stability" && galaxio report gatling'
```

```text
> Sign in       |   12 |   12 |    0
> Place order   |   12 |   12 |    0
> Pay for order |   12 |   12 |    0
> Checkout      |   12 |   12 |    0
> Home page     |   19 |   19 |    0
> Search        |   11 |   11 |    0
> Product page  |    7 |    7 |    0
[info] Simulation Stability successful.
requests    85 (85 ok, 0 failed)
```

Notice the shares of the three pages: they are close to the profile, but not equal to it, because each visitor chooses at random.

> **Known defect in `gatling-picatinny` `1.31.0`: the time of overlapping transactions.**
>
> - **Works now:** when several customers are in a transaction at once, their times are mixed up. In our check 20 customers spent 2 seconds each in a transaction, and the report showed from 6 ms to 11.5 s.
> - **Expected:** about 2 s for each of them.
> - **Not affected:** the number of transactions, their failures, and the time while only one customer is in the transaction, as in `Debug`.
> - **Fix:** planned for Picatinny 2.0.

## What We Have Now

We have a load test of our own with two kinds of people in it: visitors from a profile, and customers with their own data, tokens, and a transaction. The finished code is in [`examples/tutorials/checkout`](../../examples/tutorials/checkout): we can compare it with ours.

The next lesson is [Set Requirements and Get a Verdict](requirements.md): there this test decides by itself whether the shop is fast enough.

For everything else Picatinny can do in this project, see [Picatinny Integration](../reference/picatinny.md) and the [documentation of `gatling-picatinny`](https://github.com/galax-io/gatling-picatinny).
