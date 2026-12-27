# Tutorial: Turn an OpenAPI Description into a Load Test

In this tutorial we will describe a small shop in an OpenAPI file, let `galaxio` generate a load-test project from it, and make the generated requests work together: the shop gives us an order number, and we order with it.

We continue where [Create a Project and Get Your First Report](first-report.md) ended: `galaxio` is installed, Docker is running, and we are in the directory `perf-tests`. We leave it, because we are going to create another project next to it:

```bash
cd ..
```

The test runs in the Galaxio runtime image; [your own image](first-report.md#4-run-the-test) works as well.

## 1. Describe the Shop

We create `openapi.yaml`:

```yaml
openapi: 3.0.3
info:
  title: Shop
  version: 1.0.0
servers:
  - url: http://shop:8080

paths:
  /get:
    get:
      tags: [shop]
      operationId: searchProducts
      parameters:
        - {name: query, in: query, required: true, schema: {type: string}}
      responses:
        "200": {description: The products that match the query}

  /uuid:
    get:
      tags: [shop]
      operationId: newOrderId
      responses:
        "200": {description: The number for a new order}

  /anything/orders:
    post:
      tags: [shop]
      operationId: createOrder
      requestBody:
        required: true
        content:
          application/json:
            schema:
              type: object
              required: [orderId, sku, quantity]
              properties:
                orderId: {type: string, format: uuid}
                sku: {type: string}
                quantity: {type: integer}
      responses:
        "200": {description: The order was accepted}

  /anything/orders/{orderId}:
    get:
      tags: [shop]
      operationId: getOrder
      parameters:
        - {name: orderId, in: path, required: true, schema: {type: string, format: uuid}}
      responses:
        "200": {description: The order}
```

The file describes four requests: search for a product, get a number for a new order, create the order, and read it.

## 2. Generate the Project

The command is called `swagger`, and it reads OpenAPI 3 as well:

```bash
galaxio generate swagger --from ./openapi.yaml --init --dest ./shop-tests \
  --package org.galaxio.performance --set Name=shop
```

```text
Generated 1 action files, 1 scenario files, 1 body files in /home/you/shop-tests
Files written: 21, skipped: 0, conflicts: 0, overwritten: 0
```

We move the description into the project, so that they stay together, and look at the generated requests:

```bash
mv openapi.yaml shop-tests/
cd shop-tests
cat src/test/scala/org/galaxio/performance/shop/cases/ShopActions.scala
```

```text
object ShopActions {
  val searchProducts = http("GET /get")
    .get("/get")
    .queryParam("query", "${query}")
    .check(status is 200)
  val newOrderId = http("GET /uuid")
    .get("/uuid")
    .check(status is 200)
  val createOrder = http("POST /anything/orders")
    .post("/anything/orders")
    .body(ElFileBody("bodies/createOrder.json")).asJson
    .check(status is 200)
  val getOrder = http("GET /anything/orders/{orderId}")
    .get("/anything/orders/${orderId}")
    .check(status is 200)
}
```

Notice that every `operationId` became a request. Around them we have a complete project from the Galaxio template, with a scenario that sends the requests in the order of the file.

> **Known defect in `galaxio` `0.23.0`: variables in generated code.**
>
> - **Works now:** a variable is written as `${orderId}`. Gatling 3.13 does not read this old form, and sends the text `${orderId}` itself. A request can even succeed with it.
> - **Expected:** `#{orderId}`, which Gatling replaces with the value.
> - **What to do:** write `#{...}`. We do it in the next step.
> - **Fix:** comes with a later version of `galaxio`.

## 3. Connect the Requests

The description does not say that the number from `/uuid` belongs into the order, or which products exist. We add both.

We create `src/test/scala/org/galaxio/performance/shop/feeders/ProductFeeder.scala`:

```scala
package org.galaxio.performance.shop.feeders

import io.gatling.core.feeder.Feeder
import org.galaxio.gatling.feeders.faker.Predef._
import org.galaxio.gatling.feeders.faker._

object ProductFeeder {

  private val catalog: Seq[Map[String, Any]] = Seq(
    Map("query" -> "coffee", "sku" -> "COFFEE-250"),
    Map("query" -> "tea", "sku"    -> "TEA-100"),
    Map("query" -> "sugar", "sku"  -> "SUGAR-500"),
  )

  val products: Feeder[Any] = GeneratedFeeder
    .records(Faker.oneOf(catalog))
    .withGenerated("quantity", Faker.number.int(1, 5))
}
```

The feeder comes from `gatling-picatinny`, which is already in the generated project. Every customer takes a random product from the catalog, and a quantity from 1 to 5. The products are a list, because a shop sells only what it knows; the quantity can be any number, so Picatinny generates it.

We put the values into the body of the order, in `src/test/resources/bodies/createOrder.json`:

```json
{
  "orderId": "#{orderId}",
  "sku": "#{sku}",
  "quantity": #{quantity}
}
```

We save the number from the first answer, use it in the next requests, and check the answers. We replace `src/test/scala/org/galaxio/performance/shop/cases/ShopActions.scala`:

```scala
package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._

object ShopActions {

  val searchProducts = http("GET /get")
    .get("/get")
    .queryParam("query", "#{query}")
    .check(
      status.is(200),
      jsonPath("$.args.query[0]").is("#{query}"),
    )

  val newOrderId = http("GET /uuid")
    .get("/uuid")
    .check(
      status.is(200),
      jsonPath("$.uuid").saveAs("orderId"),
    )

  val createOrder = http("POST /anything/orders")
    .post("/anything/orders")
    .body(ElFileBody("bodies/createOrder.json"))
    .asJson
    .check(
      status.is(200),
      jsonPath("$.json.orderId").is("#{orderId}"),
      jsonPath("$.json.sku").is("#{sku}"),
    )

  val getOrder = http("GET /anything/orders/{orderId}")
    .get("/anything/orders/#{orderId}")
    .check(
      status.is(200),
      jsonPath("$.url").transform(_.split('/').last).is("#{orderId}"),
    )
}
```

`saveAs("orderId")` keeps the number for this customer, and `#{orderId}` reads it.

The scenario gives a product to each customer. We replace `src/test/scala/org/galaxio/performance/shop/scenarios/ShopScenario.scala`:

```scala
package org.galaxio.performance.shop.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.shop.cases._
import org.galaxio.performance.shop.feeders._

object ShopScenario {
  def apply(): ScenarioBuilder = new ShopScenario().scn
}

class ShopScenario {

  val scn: ScenarioBuilder = scenario("Shop Scenario")
    .feed(ProductFeeder.products)
    .exec(ShopActions.searchProducts)
    .exec(ShopActions.newOrderId)
    .exec(ShopActions.createOrder)
    .exec(ShopActions.getOrder)

}
```

Now let's see which scenario `Debug` runs:

```bash
grep inject src/test/scala/org/galaxio/performance/shop/Debug.scala
```

```text
    HttpScenario().inject(atOnceUsers(1)),
```

`HttpScenario` belongs to the template and sends only `GET /`.

> **Known defect in `galaxio` `0.23.0`: the generated scenario does not run.**
>
> - **Works now:** `Debug`, `Stability`, and `MaxPerformance` run `HttpScenario`, and pass without a single request of our description.
> - **Expected:** they run the generated `ShopScenario`.
> - **What to do:** put `ShopScenario` into the simulations. We do it now.
> - **Fix:** comes with a later version of `galaxio`.

We replace `src/test/scala/org/galaxio/performance/shop/Debug.scala`:

```scala
package org.galaxio.performance.shop

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.shop.scenarios._

class Debug extends Simulation {
  org.galaxio.gatling.utils.Utility.diagnostics()

  setUp(
    ShopScenario().inject(atOnceUsers(1)),
  ).protocols(
    httpProtocol,
  ).maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )

}
```

## 4. Run the Test

`go-httpbin`, a small HTTP service, plays the shop. We start it as in the first lesson:

```bash
docker network create shop
docker run -d --name shop --network shop mccutchen/go-httpbin:2.22.1
docker ps --filter name=shop --format '{{.Names}}: {{.State}}'
```

```text
shop: running
```

One customer goes through the shop:

```bash
chmod -R a+rwX .
docker run --rm --network shop \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.11.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://shop:8080 "Gatling/testOnly org.galaxio.performance.shop.Debug"'
```

```text
> GET /get                           |    1 |    1 |    0
> GET /uuid                          |    1 |    1 |    0
> POST /anything/orders              |    1 |    1 |    0
> GET /anything/orders/{orderId}     |    1 |    1 |    0
Global: count of failed events is less than or equal to 0.0 : true (actual : 0.0)
[info] Simulation Debug successful.
```

Notice the last request: it asked for the very order that this customer had created, and the check compared the numbers.

## 5. Add Load

`Stability` sends a steady flow of customers. We give it the same scenario and the same requirements, and replace `src/test/scala/org/galaxio/performance/shop/Stability.scala`:

```scala
package org.galaxio.performance.shop

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.shop.scenarios._

class Stability extends Simulation {
  val injector = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )

  org.galaxio.gatling.utils.Utility.banner(injector)

  setUp(
    ShopScenario().inject(
      injector,
    ),
  ).protocols(
    httpProtocol,
  ).maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )

}
```

We ask for two new customers per second for 20 seconds:

```bash
docker run --rm --network shop \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.11.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://shop:8080 -Dintensity="120 rpm" -DstageDuration="20 seconds" -DtestDuration="1 minute" "Gatling/testOnly org.galaxio.performance.shop.Stability"'
```

```text
[info] Simulation Stability successful.
```

```bash
galaxio report gatling
```

```text
requests    164 (164 ok, 0 failed)
```

We have 41 customers with four requests each.

## 6. Follow a Change of the API

The shop learns to cancel orders. We add the request to the end of the description and replace `openapi.yaml`:

```yaml
openapi: 3.0.3
info:
  title: Shop
  version: 1.0.0
servers:
  - url: http://shop:8080

paths:
  /get:
    get:
      tags: [shop]
      operationId: searchProducts
      parameters:
        - {name: query, in: query, required: true, schema: {type: string}}
      responses:
        "200": {description: The products that match the query}

  /uuid:
    get:
      tags: [shop]
      operationId: newOrderId
      responses:
        "200": {description: The number for a new order}

  /anything/orders:
    post:
      tags: [shop]
      operationId: createOrder
      requestBody:
        required: true
        content:
          application/json:
            schema:
              type: object
              required: [orderId, sku, quantity]
              properties:
                orderId: {type: string, format: uuid}
                sku: {type: string}
                quantity: {type: integer}
      responses:
        "200": {description: The order was accepted}

  /anything/orders/{orderId}:
    get:
      tags: [shop]
      operationId: getOrder
      parameters:
        - {name: orderId, in: path, required: true, schema: {type: string, format: uuid}}
      responses:
        "200": {description: The order}
    delete:
      tags: [shop]
      operationId: cancelOrder
      parameters:
        - {name: orderId, in: path, required: true, schema: {type: string, format: uuid}}
      responses:
        "200": {description: The order was cancelled}
```

We have changed the generated files, and do not want to lose that. So we generate into a separate directory, without `--init`, and take from there only what is new:

```bash
galaxio generate swagger --from ./openapi.yaml --dest ../generated \
  --package org.galaxio.performance.shop
grep -A 2 cancelOrder ../generated/cases/ShopActions.scala
```

```text
  val cancelOrder = http("DELETE /anything/orders/{orderId}")
    .delete("/anything/orders/${orderId}")
    .check(status is 200)
```

We add `cancelOrder` to our requests, with `#{orderId}` and checks, and replace `src/test/scala/org/galaxio/performance/shop/cases/ShopActions.scala`:

```scala
package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._

object ShopActions {

  val searchProducts = http("GET /get")
    .get("/get")
    .queryParam("query", "#{query}")
    .check(
      status.is(200),
      jsonPath("$.args.query[0]").is("#{query}"),
    )

  val newOrderId = http("GET /uuid")
    .get("/uuid")
    .check(
      status.is(200),
      jsonPath("$.uuid").saveAs("orderId"),
    )

  val createOrder = http("POST /anything/orders")
    .post("/anything/orders")
    .body(ElFileBody("bodies/createOrder.json"))
    .asJson
    .check(
      status.is(200),
      jsonPath("$.json.orderId").is("#{orderId}"),
      jsonPath("$.json.sku").is("#{sku}"),
    )

  val getOrder = http("GET /anything/orders/{orderId}")
    .get("/anything/orders/#{orderId}")
    .check(
      status.is(200),
      jsonPath("$.url").transform(_.split('/').last).is("#{orderId}"),
    )

  val cancelOrder = http("DELETE /anything/orders/{orderId}")
    .delete("/anything/orders/#{orderId}")
    .check(
      status.is(200),
      jsonPath("$.method").is("DELETE"),
      jsonPath("$.url").transform(_.split('/').last).is("#{orderId}"),
    )
}
```

The customer cancels the order at the end. We replace `src/test/scala/org/galaxio/performance/shop/scenarios/ShopScenario.scala`:

```scala
package org.galaxio.performance.shop.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.shop.cases._
import org.galaxio.performance.shop.feeders._

object ShopScenario {
  def apply(): ScenarioBuilder = new ShopScenario().scn
}

class ShopScenario {

  val scn: ScenarioBuilder = scenario("Shop Scenario")
    .feed(ProductFeeder.products)
    .exec(ShopActions.searchProducts)
    .exec(ShopActions.newOrderId)
    .exec(ShopActions.createOrder)
    .exec(ShopActions.getOrder)
    .exec(ShopActions.cancelOrder)

}
```

```bash
docker run --rm --network shop \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.11.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://shop:8080 "Gatling/testOnly org.galaxio.performance.shop.Debug"'
```

```text
> DELETE /anything/orders/{orderId}  |    1 |    1 |    0
> request count                      |    5 |    5 |    0
[info] Simulation Debug successful.
```

## 7. Clean Up

We stop the shop, and remove its network and the directory we compared with. The project stays:

```bash
docker rm -f shop
docker network rm shop
rm -r ../generated
```

## What We Have Now

We have a load test that came from an OpenAPI file and works as a customer does: it searches, orders, reads the order, and cancels it. The finished code is in [`examples/tutorials/openapi`](../../examples/tutorials/openapi): we can compare it with ours.

If your own description gives a project that does not compile or fails, see [Project Generated from OpenAPI](../how-to/troubleshoot.md#project-generated-from-openapi).

To start from something else, see [Turn a Postman Collection into a Load Test](postman.md) and [Add a Browser Recording to a Load Test](har.md). For the other ways to generate into an existing project, see the [guide of `galaxio`](https://github.com/galax-io/galaxio-cli/blob/v0.23.0/docs/how-to/generate-gatling-scripts.md). The generator writes Scala with `sbt`. More of what Picatinny generates is in the lesson [Simulate a Realistic Checkout with `gatling-picatinny`](checkout.md), after [Set Up the Demo Project](setup.md).
