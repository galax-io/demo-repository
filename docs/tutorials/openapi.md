# Tutorial: Turn an OpenAPI Description into a Load Test

In this tutorial we will describe a small shop in an OpenAPI file, let `galaxio` generate a load-test project from it, and make the generated requests work together: the shop gives us an order number, and we order with it.

We continue where [Create a Project and Get Your First Report](first-report.md) ended: `galaxio` is installed, Docker is running, and we are in the directory `perf-tests`. We leave it, because we are going to create another project next to it:

```bash
cd ..
```

The test runs in the Galaxio runtime image; [your own image](first-report.md#4-run-the-test) works as well.

This lesson needs a `galaxio` newer than `0.24.0`. If `galaxio version` names an older one, `galaxio update` installs the latest.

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
Files written: 20, skipped: 0, conflicts: 0, overwritten: 0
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
    .queryParam("query", "#{query}")
    .check(status is 200)

  val newOrderId = http("GET /uuid")
    .get("/uuid")
    .check(status is 200)

  val createOrder = http("POST /anything/orders")
    .post("/anything/orders")
    .body(ElFileBody("bodies/createOrder.json"))
    .asJson
    .check(status is 200)

  val getOrder = http("GET /anything/orders/{orderId}")
    .get("/anything/orders/#{orderId}")
    .check(status is 200)

}
```

Notice that every `operationId` became a request. Around them we have a complete project from the Galaxio template, with a scenario that sends the requests in the order of the file.

`#{query}` and `#{orderId}` are variables: Gatling puts a value in their place. The values have a file of their own:

```bash
cat src/test/scala/org/galaxio/performance/shop/feeders/ShopFeeder.scala
```

```text
  val shop = Array(
    Map[String, Any](
      // GET /get, query "query": made up from the type string
      "query" -> "text",

      // TODO GET /anything/orders/{orderId}, path "orderId": the specification has no value
      // POST /anything/orders, body "orderId"
      // "orderId" -> "",

      // POST /anything/orders, body "sku": made up from the type string
      "sku" -> "text",

      // POST /anything/orders, body "quantity": made up from the type integer
      "quantity" -> 1,
    ),
  ).circular
```

The comment above a value says which requests use it and where it comes from. Our description has no examples, so `galaxio` made the values up from their types. Notice the `TODO`: which order to read, `galaxio` cannot know, and leaves the number to us.

## 3. Connect the Requests

The description does not say that the number from `/uuid` belongs into the order, or which products exist. We add both.

First the products. We replace `src/test/scala/org/galaxio/performance/shop/feeders/ShopFeeder.scala`:

```scala
package org.galaxio.performance.shop.feeders

import io.gatling.core.feeder.Feeder
import org.galaxio.gatling.feeders.faker.Predef._
import org.galaxio.gatling.feeders.faker._

object ShopFeeder {

  private val catalog: Seq[Map[String, Any]] = Seq(
    Map("query" -> "coffee", "sku" -> "COFFEE-250"),
    Map("query" -> "tea", "sku"    -> "TEA-100"),
    Map("query" -> "sugar", "sku"  -> "SUGAR-500"),
  )

  val shop: Feeder[Any] = GeneratedFeeder
    .records(Faker.oneOf(catalog))
    .withGenerated("quantity", Faker.number.int(1, 5))
}
```

This feeder comes from `gatling-picatinny`, which is already in the generated project. Every customer takes a random product from the catalog, and a quantity from 1 to 5. The products are a list, because a shop sells only what it knows; the quantity can be any number, so Picatinny generates it.

The feeder has no `orderId`: the shop gives us the number. We save it from the first answer, use it in the next requests, and check the answers. We replace `src/test/scala/org/galaxio/performance/shop/cases/ShopActions.scala`:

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

`saveAs("orderId")` keeps the number for this customer, and `#{orderId}` reads it. The body of the order needs no change: `bodies/createOrder.json` has the same variables.

The scenario and the simulations need no change either. Let's see what `Debug` runs:

```bash
grep -E 'inject|count' src/test/scala/org/galaxio/performance/shop/Debug.scala
```

```text
    ShopScenario().inject(atOnceUsers(1)),
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(4),
```

`ShopScenario` is the generated scenario: it takes the values from `ShopFeeder` and sends our four requests. `Debug` passes only when all four succeed. A request without a value for its variable is not sent, so `Debug` notices it too.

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
Global: count of successful events is greater than or equal to 4.0 : true (actual : 4.0)
[info] Simulation Debug successful.
```

Notice the last request: it asked for the very order that this customer had created, and the check compared the numbers.

## 5. Add Load

`Stability` sends a steady flow of customers through the same scenario. It has no requirements yet, so a failed request would not fail it. We add them, and replace `src/test/scala/org/galaxio/performance/shop/Stability.scala`:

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

We have changed some of the generated files, and do not want to lose that. We generate into the project again, and `--if-exists suffix` tells `galaxio` to leave our files alone and to write a copy next to each file that differs:

```bash
galaxio generate swagger --from ./openapi.yaml --init --dest . --if-exists suffix \
  --package org.galaxio.performance --set Name=shop
find src -name '*.generated' | sort
```

```text
Files written: 5, skipped: 15, conflicts: 0, overwritten: 0
src/test/scala/org/galaxio/performance/shop/Debug.scala.generated
src/test/scala/org/galaxio/performance/shop/Stability.scala.generated
src/test/scala/org/galaxio/performance/shop/cases/ShopActions.scala.generated
src/test/scala/org/galaxio/performance/shop/feeders/ShopFeeder.scala.generated
src/test/scala/org/galaxio/performance/shop/scenarios/ShopScenario.scala.generated
```

`sbt` does not compile the copies, so the project still works. We never touched `Debug` and `ShopScenario`, so we take their new versions as they are:

```bash
shop=src/test/scala/org/galaxio/performance/shop
mv $shop/Debug.scala.generated $shop/Debug.scala
mv $shop/scenarios/ShopScenario.scala.generated $shop/scenarios/ShopScenario.scala
grep -E 'gte|cancelOrder' $shop/Debug.scala $shop/scenarios/ShopScenario.scala
```

```text
src/test/scala/org/galaxio/performance/shop/Debug.scala:      global.successfulRequests.count.gte(5),
src/test/scala/org/galaxio/performance/shop/scenarios/ShopScenario.scala:    .exec(ShopActions.cancelOrder)
```

`Debug` now asks for five requests, and the customer cancels the order at the end. In `ShopActions` we have checks of our own, so we take only the new request from the copy:

```bash
grep -A 2 cancelOrder $shop/cases/ShopActions.scala.generated
```

```text
  val cancelOrder = http("DELETE /anything/orders/{orderId}")
    .delete("/anything/orders/#{orderId}")
    .check(status is 200)
```

We add `cancelOrder` to our requests, with checks of the answer, and replace `src/test/scala/org/galaxio/performance/shop/cases/ShopActions.scala`:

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

The other copies have nothing new for us: they differ only where we made changes. We delete them and run the test:

```bash
find src -name '*.generated' -delete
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

We stop the shop and remove its network. The project stays:

```bash
docker rm -f shop
docker network rm shop
```

## What We Have Now

We have a load test that came from an OpenAPI file and works as a customer does: it searches, orders, reads the order, and cancels it. The description and the files we wrote are in [`examples/tutorials/openapi`](../../examples/tutorials/openapi): we can compare them with ours.

If the project from your own description fails, see [Project Generated from OpenAPI](../how-to/troubleshoot.md#project-generated-from-openapi).

To start from something else, see [Turn a Postman Collection into a Load Test](postman.md) and [Add a Browser Recording to a Load Test](har.md). For the other ways to generate into an existing project, see the [guide of `galaxio`](https://github.com/galax-io/galaxio-cli/blob/main/docs/how-to/generate-gatling-scripts.md). The generator writes Scala with `sbt`. More of what Picatinny generates is in the lesson [Simulate a Realistic Checkout with `gatling-picatinny`](checkout.md), after [Set Up the Demo Project](setup.md).
