# Tutorial: Turn a Postman Collection into a Load Test

In this tutorial we will take a Postman collection, which many teams have already, and make a load test of it. One command turns the collection into a project with its requests; we connect them and add checks.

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
      "name": "Orders",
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
        },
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

It has three requests: search for a product, get a number for a new order, and create the order. Two values are variables: `{{baseUrl}}` is defined in the collection, and `{{orderId}}` is the answer to the request before.

## 2. Generate the Project

```bash
galaxio generate postman --from ./shop.postman_collection.json --init --dest ./postman-tests \
  --package org.galaxio.performance --set Name=shop
```

```text
Generated 1 action files, 1 scenario files, 1 body files in /home/you/postman-tests
Files written: 21, skipped: 0, conflicts: 0, overwritten: 0
```

This is a complete project. We move the collection into it and look at what became of our requests:

```bash
mv shop.postman_collection.json postman-tests/
cd postman-tests
cat src/test/scala/org/galaxio/performance/shop/cases/OrdersActions.scala
cat src/test/scala/org/galaxio/performance/shop/scenarios/OrdersScenario.scala
```

```text
  val searchProducts = http("GET /get")
    .get("/get")
    .queryParam("query", "${query}")
  val getOrderNumber = http("GET /uuid")
    .get("/uuid")
  val createOrder = http("POST /anything/orders")
    .post("/anything/orders")
    .header("Content-Type", "application/json")
    .body(ElFileBody("bodies/createOrder.json")).asJson
    .exec(OrdersActions.searchProducts)
    .exec(OrdersActions.getOrderNumber)
    .exec(OrdersActions.createOrder)
```

The folder of the collection became a file with requests, a scenario that sends them in the same order, and a file with the body.

## 3. Connect the Requests

Three things are left for us. Two of them are known defects of `galaxio`, which a later version will fix:

| | Works now | What we do |
| --- | --- | --- |
| Variables | written as `${orderId}`, which Gatling 3.13 does not read: it sends this text itself | write `#{orderId}`, or the value |
| Simulations | run a request of the template, `GET /`, and not ours | put our scenario into them |
| Checks | none: the tests of a collection are JavaScript and stay in Postman | write our own |

First the requests: the search gets its value, the number of the order is saved for the next request, and each answer is checked. We replace `src/test/scala/org/galaxio/performance/shop/cases/OrdersActions.scala`:

```scala
package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._

object OrdersActions {

  val searchProducts = http("GET /get")
    .get("/get")
    .queryParam("query", "coffee")
    .check(
      status.is(200),
      jsonPath("$.args.query[0]").is("coffee"),
    )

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
    )
}
```

We replace `src/test/resources/bodies/createOrder.json`:

```json
{
  "orderId": "#{orderId}",
  "sku": "COFFEE-250",
  "quantity": 2
}
```

Then the simulations. We replace `src/test/scala/org/galaxio/performance/shop/Debug.scala`:

```scala
package org.galaxio.performance.shop

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.shop.scenarios._

class Debug extends Simulation {

  setUp(
    OrdersScenario().inject(atOnceUsers(1)),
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
    OrdersScenario().inject(injector),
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

We have a load test that began as a Postman collection: one command brought the addresses, the bodies, and the order of the requests, and we added the checks. The finished code is in [`examples/tutorials/postman`](../../examples/tutorials/postman): we can compare it with ours.

If your collection signs in, look at its requests after `galaxio generate`. The header for a bearer token or an API key is taken over, together with its value, so a token written in the collection gets into the code. Basic and OAuth 2.0 are not taken over yet, and `galaxio` does not warn about it. How to sign in with a token from the environment, we learn in the next lesson, [Add a Browser Recording to a Load Test](har.md).

If there is an OpenAPI description of your service, start with it instead: see [Turn an OpenAPI Description into a Load Test](openapi.md).
