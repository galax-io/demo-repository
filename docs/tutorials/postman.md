# Tutorial: Turn a Postman Collection into a Load Test

In this tutorial we will take a Postman collection, which many teams have already, and make a load test of it. `galaxio` generates the project and the requests; we add the data and the checks.

We continue where [Create a Project and Get Your First Report](first-report.md) ended: `galaxio` is installed, Docker is running, and we are in the directory `perf-tests`. We leave it, because we are going to create another project next to it:

```bash
cd ..
```

The test runs in the Galaxio runtime image; [your own image](first-report.md#4-run-the-test) works as well.

## 1. Take a Collection

In Postman, a collection becomes a file with **Export**, in the format Collection v2.1. We do not need Postman for this lesson, and write a small one ourselves. We create `shop.postman_collection.json`:

```json
{
  "info": {
    "name": "Shop",
    "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json"
  },
  "variable": [{ "key": "baseUrl", "value": "http://shop:8080" }],
  "item": [
    {
      "name": "Catalog",
      "item": [
        {
          "name": "Search products",
          "request": {
            "method": "GET",
            "url": {
              "raw": "{{baseUrl}}/get?query=coffee",
              "host": ["{{baseUrl}}"],
              "path": ["get"],
              "query": [{ "key": "query", "value": "coffee" }]
            }
          }
        }
      ]
    },
    {
      "name": "Orders",
      "item": [
        {
          "name": "Get order number",
          "request": {
            "method": "GET",
            "url": { "raw": "{{baseUrl}}/uuid", "host": ["{{baseUrl}}"], "path": ["uuid"] }
          }
        },
        {
          "name": "Create order",
          "request": {
            "method": "POST",
            "header": [{ "key": "Content-Type", "value": "application/json" }],
            "body": { "mode": "raw", "raw": "{\"orderId\": \"{{orderId}}\", \"sku\": \"COFFEE-250\", \"quantity\": 2}" },
            "url": { "raw": "{{baseUrl}}/anything/orders", "host": ["{{baseUrl}}"], "path": ["anything", "orders"] }
          }
        }
      ]
    }
  ]
}
```

It has two folders and three requests: search for a product, get a number for a new order, and create the order. Two values are variables: `{{baseUrl}}` is defined in the collection, and `{{orderId}}` comes from another request.

## 2. Generate the Project

```bash
galaxio generate postman --from ./shop.postman_collection.json --init --dest ./postman-tests \
  --package org.galaxio.performance --set Name=shop
```

```text
Generated 2 action files, 2 scenario files, 1 body files in /home/you/postman-tests
Files written: 23, skipped: 0, conflicts: 0, overwritten: 0
```

Every folder of the collection became a file with requests and a scenario. We move the collection into the project and look at the orders:

```bash
mv shop.postman_collection.json postman-tests/
cd postman-tests
cat src/test/scala/org/galaxio/performance/shop/cases/OrdersActions.scala
cat src/test/resources/bodies/createOrder.json
```

```text
object OrdersActions {
  val getOrderNumber = http("GET /uuid")
    .get("/uuid")
  val createOrder = http("POST /anything/orders")
    .post("/anything/orders")
    .header("Content-Type", "application/json")
    .body(ElFileBody("bodies/createOrder.json")).asJson
}
{
  "orderId": "${orderId}",
  "sku": "COFFEE-250",
  "quantity": 2
}
```

Notice what the generator could not know. There are no checks: the tests of a collection are JavaScript, and they stay in Postman. And nothing says that the order needs the number from the request before it.

> **Known defect in `galaxio`: variables in generated code.**
>
> - **Works now:** a variable is written as `${orderId}`. Gatling 3.13 does not read this old form, and sends the text `${orderId}` itself.
> - **Expected:** `#{orderId}`, which Gatling replaces with the value.
> - **What to do:** write `#{...}`. We do it in the next step.
> - **Fix:** comes with a later version of `galaxio`.

## 3. Add Data and Checks

In Postman everybody searches for coffee. Our customers buy different things. We create `src/test/resources/products.csv`:

```csv
query,sku
coffee,COFFEE-250
tea,TEA-100
sugar,SUGAR-500
```

We replace `src/test/scala/org/galaxio/performance/shop/cases/CatalogActions.scala`:

```scala
package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._

object CatalogActions {

  val searchProducts = http("GET /get")
    .get("/get")
    .queryParam("query", "#{query}")
    .check(
      status.is(200),
      jsonPath("$.args.query[0]").is("#{query}"),
    )
}
```

We replace `src/test/scala/org/galaxio/performance/shop/cases/OrdersActions.scala`:

```scala
package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._

object OrdersActions {

  val getOrderNumber = http("GET /uuid")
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
}
```

`saveAs("orderId")` keeps the number for this customer. The body reads it, together with the product. We replace `src/test/resources/bodies/createOrder.json`:

```json
{
  "orderId": "#{orderId}",
  "sku": "#{sku}",
  "quantity": 2
}
```

A folder is not a customer: in life, one person searches and then orders. We write one scenario of both folders. We create `src/test/scala/org/galaxio/performance/shop/scenarios/CustomerScenario.scala`:

```scala
package org.galaxio.performance.shop.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.shop.cases._

object CustomerScenario {

  private val products = csv("products.csv").circular

  def apply(): ScenarioBuilder = scenario("Customer")
    .feed(products)
    .exec(CatalogActions.searchProducts)
    .exec(OrdersActions.getOrderNumber)
    .exec(OrdersActions.createOrder)
}
```

The simulations of the project still run a scenario of the template, `GET /`, and would pass without a single request of our collection. This is the second [known defect](openapi.md#3-connect-the-requests) of the generator. We put our scenario into both. We replace `src/test/scala/org/galaxio/performance/shop/Debug.scala`:

```scala
package org.galaxio.performance.shop

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.shop.scenarios._

class Debug extends Simulation {

  setUp(
    CustomerScenario().inject(atOnceUsers(1)),
  ).protocols(
    httpProtocol,
  ).maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )

}
```

We replace `src/test/scala/org/galaxio/performance/shop/Stability.scala`:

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
    CustomerScenario().inject(injector),
  ).protocols(
    httpProtocol,
  ).maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )

}
```

We do not need the two generated scenarios any more:

```bash
rm src/test/scala/org/galaxio/performance/shop/scenarios/CatalogScenario.scala src/test/scala/org/galaxio/performance/shop/scenarios/OrdersScenario.scala
```

## 4. Run the Test

`go-httpbin`, a small HTTP service, plays the shop:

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
> GET /get              |    1 |    1 |    0
> GET /uuid             |    1 |    1 |    0
> POST /anything/orders |    1 |    1 |    0
Global: count of failed events is less than or equal to 0.0 : true (actual : 0.0)
[info] Simulation Debug successful.
```

Then we send two new customers per second for 20 seconds:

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
requests    123 (123 ok, 0 failed)
```

We have 41 customers with three requests each.

## 5. Clean Up

```bash
docker rm -f shop
docker network rm shop
```

## What We Have Now

We have a load test that began as a Postman collection: the addresses and bodies came from the file, the data and checks from us. The finished code is in [`examples/tutorials/postman`](../../examples/tutorials/postman): we can compare it with ours.

The next lesson is [Add a Browser Recording to a Load Test](har.md): there our customers learn to sign in. If there is an OpenAPI description of your service, start with it instead: see [Turn an OpenAPI Description into a Load Test](openapi.md).
