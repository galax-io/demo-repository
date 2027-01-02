# Tutorial: Turn a Postman Collection into a Load Test

In this tutorial we will take a Postman collection, which many teams have already, and make a load test of it. One command turns the collection into a project with its requests; we connect them and add checks.

We continue where [Create a Project and Get Your First Report](first-report.md) ended: `galaxio` is installed, Docker is running, and we are in the directory `perf-tests`. We leave it, because we are going to create another project next to it:

```bash
cd ..
```

This lesson needs `galaxio` `0.25.0` or newer. If `galaxio version` names an older one, `galaxio update` installs the latest.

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
Files written: 20, skipped: 0, conflicts: 0, overwritten: 0
```

This is a complete project. We move the collection into it and look at what became of our requests:

```bash
mv shop.postman_collection.json postman-tests/
cd postman-tests
cat src/test/scala/org/galaxio/performance/shop/cases/OrdersActions.scala
```

```text
  val searchProducts = http("GET /get")
    .get("/get")
    .queryParam("query", "#{query}")

  val getOrderNumber = http("GET /uuid")
    .get("/uuid")

  val createOrder = http("POST /anything/orders")
    .post("/anything/orders")
    .header("Content-Type", "application/json")
    .body(ElFileBody("bodies/createOrder.json"))
    .asJson
```

The folder of the collection became a file with requests. `#{query}` is a variable: Gatling puts a value in its place. The values have a file of their own:

```bash
cat src/test/scala/org/galaxio/performance/shop/feeders/OrdersFeeder.scala
```

```text
      // GET /get, query "query": value from the collection
      "query" -> "coffee",

      // TODO POST /anything/orders, body "orderId": the specification has no value
      // "orderId" -> "",
```

The collection knows what to search for, and `galaxio` took that over. Notice the `TODO`: the number of the order comes from the shop, so the collection has no value for it.

There is also a scenario that sends the requests in the order of the collection, and `Debug` and `Stability` run it.

## 3. Connect the Requests

Two things are left for us: to pass the number of the order from one request to the next, and to check the answers. The tests of a collection are JavaScript and stay in Postman.

We replace `src/test/scala/org/galaxio/performance/shop/cases/OrdersActions.scala`:

```scala
package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._

object OrdersActions {

  val searchProducts = http("GET /get")
    .get("/get")
    .queryParam("query", "#{query}")
    .check(
      status.is(200),
      jsonPath("$.args.query[0]").is("#{query}"),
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

`saveAs("orderId")` keeps the number for this customer, and the body of the order reads it: `bodies/createOrder.json` has this variable already.

`Debug` needs no change: it passes only when all three requests succeed. `Stability` has no requirements yet, so a failed request would not fail it. We add them. We replace `src/test/scala/org/galaxio/performance/shop/Stability.scala`:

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
  galaxioteam/gatling-sbt-runtime:17-0.12.0 \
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
  galaxioteam/gatling-sbt-runtime:17-0.12.0 \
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

We have a load test that began as a Postman collection: one command brought the requests, their values, and their order, and we connected them and added the checks. The finished code is in [`examples/tutorials/postman`](../../examples/tutorials/postman): we can compare it with ours.

Our collection does not sign in. If yours does, `galaxio` `0.27.0` or newer puts the authorization in `cases/AuthActions.scala`. For Basic, Bearer, API key, and OAuth 2.0, the request gets a variable such as `Bearer #{token}`, and the value comes from the environment through `simulation.conf`, for example `token = ${?TOKEN}`. For JWT Bearer, `AuthActions` signs the token itself: the request sends `Bearer #{jwt}`, and the environment gives the signing key, such as `jwtSecret = ${?JWT_SECRET}`. A test that gets its token from a sign-in service does that at the marked line of `AuthActions`. In the next lesson, [Add a Browser Recording to a Load Test](har.md), we take an `AuthActions` into our project.

`galaxio` also keeps cookies and `password` fields in JSON or forms out of the code: the request gets a variable, and the file in `feeders/` a line marked `TODO`. It does not recognize every secret: a password in a plain text or XML body, a `pin` in JSON, or a signature in the address is copied as it is. Before you commit, read every generated file: a secret in the path of an address or in a pre-request script ends up in `cases/`. A real collection can hold secrets too, so keep it out of the repository unless you have checked it.

If there is an OpenAPI description of your service, start with it instead: see [Turn an OpenAPI Description into a Load Test](openapi.md).
