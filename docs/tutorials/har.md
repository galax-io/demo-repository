# Tutorial: Add a Browser Recording to a Load Test

In this tutorial we will take a recording of a browser, a HAR file, and add what it shows to our load test: customers who sign in. A recording also holds things that must not get into a repository, and we will keep them out.

We continue where [Turn a Postman Collection into a Load Test](postman.md) ended: we are in the directory `postman-tests`. The test runs in the Galaxio runtime image; [your own image](first-report.md#4-run-the-test) works as well.

## 1. Take a Recording

Every browser can make one: open the developer tools, choose **Network**, use the site, and save everything as HAR. We do not have a real shop, so we write down what such a recording would hold: a customer signs in, a picture loads, and the customer orders. We create `shop.har`:

```json
{
  "log": {
    "version": "1.2",
    "creator": { "name": "Browser", "version": "1.0" },
    "entries": [
      {
        "startedDateTime": "2026-12-28T10:00:00.000Z",
        "time": 12,
        "request": {
          "method": "GET", "url": "http://shop:8080/bearer", "httpVersion": "HTTP/1.1",
          "headers": [
            { "name": "Accept", "value": "application/json" },
            { "name": "Authorization", "value": "Bearer my-personal-token" }
          ],
          "queryString": [], "cookies": [], "headersSize": -1, "bodySize": 0
        },
        "response": {
          "status": 200, "statusText": "OK", "httpVersion": "HTTP/1.1", "headers": [], "cookies": [],
          "content": { "size": 54, "mimeType": "application/json" }, "redirectURL": "", "headersSize": -1, "bodySize": 54
        },
        "cache": {}, "timings": { "send": 1, "wait": 10, "receive": 1 }
      },
      {
        "startedDateTime": "2026-12-28T10:00:01.000Z",
        "time": 9,
        "request": {
          "method": "GET", "url": "http://shop:8080/image/png", "httpVersion": "HTTP/1.1",
          "headers": [], "queryString": [], "cookies": [], "headersSize": -1, "bodySize": 0
        },
        "response": {
          "status": 200, "statusText": "OK", "httpVersion": "HTTP/1.1", "headers": [], "cookies": [],
          "content": { "size": 8090, "mimeType": "image/png" }, "redirectURL": "", "headersSize": -1, "bodySize": 8090
        },
        "cache": {}, "timings": { "send": 1, "wait": 7, "receive": 1 }
      },
      {
        "startedDateTime": "2026-12-28T10:00:05.000Z",
        "time": 15,
        "request": {
          "method": "POST", "url": "http://shop:8080/anything/orders", "httpVersion": "HTTP/1.1",
          "headers": [
            { "name": "Content-Type", "value": "application/json" },
            { "name": "Authorization", "value": "Bearer my-personal-token" }
          ],
          "queryString": [], "cookies": [],
          "postData": { "mimeType": "application/json", "text": "{\"orderId\": \"1001\", \"sku\": \"COFFEE-250\"}" },
          "headersSize": -1, "bodySize": 40
        },
        "response": {
          "status": 200, "statusText": "OK", "httpVersion": "HTTP/1.1", "headers": [], "cookies": [],
          "content": { "size": 400, "mimeType": "application/json" }, "redirectURL": "", "headersSize": -1, "bodySize": 400
        },
        "cache": {}, "timings": { "send": 1, "wait": 13, "receive": 1 }
      }
    ]
  }
}
```

A recording shows what really happens, and this is its danger too: the browser wrote down the token of whoever made it. We look before we do anything else:

```bash
grep -c Authorization shop.har
```

```text
2
```

Some browsers leave tokens and cookies out unless you ask for them. Passwords in the body of a request may still be there. `galaxio` keeps the secrets it recognizes out of the code, but not all of them: a password in a plain text or XML body, a one-time code, or a token in the address is copied as it is. Read what you take from the generated files before you commit it.

## 2. Generate the Requests

We have a project already, so we generate into a separate directory, without `--init`, and take from there what we need:

```bash
galaxio generate har --from ./shop.har --dest ../recorded --package org.galaxio.performance.shop
cat ../recorded/cases/ShopActions.scala
```

```text
  val getBearer = http("GET /bearer")
    .get("/bearer")
    .header("Accept", "#{accept}")
    .header("Authorization", "#{authorization}")
    .check(status is 200)

  val postAnythingOrders = http("POST /anything/orders")
    .post("/anything/orders")
    .header("Content-Type", "application/json")
    .header("Authorization", "#{authorization}")
    .body(ElFileBody("bodies/postAnythingOrders.json"))
    .asJson
    .check(status is 200)
```

Notice two things. The picture is not here: `galaxio` leaves out images, styles, scripts, and fonts, unless we add `--include-static`. And the token is not here either. `galaxio` left a variable in its place, and tells us so next to the other values:

```bash
grep -A 2 TODO ../recorded/feeders/ShopFeeder.scala
```

```text
      // TODO GET /bearer, header "Authorization": a secret, put your own
      // POST /anything/orders, header "Authorization"
      // "authorization" -> "",
```

If we wrote a token there and committed the file, everybody with access to the repository could use the account. So we pass it from outside.

## 3. Pass the Token

The request for signing in is new for us. We take it over, with a parameter for the token. We create `src/test/scala/org/galaxio/performance/shop/cases/AccountActions.scala`:

```scala
package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._

object AccountActions {

  val signIn = http("GET /bearer")
    .get("/bearer")
    .header("Authorization", s"Bearer ${getStringParam("shopToken")}")
    .check(
      status.is(200),
      jsonPath("$.authenticated").is("true"),
    )
}
```

The parameter gets its value from the environment. We replace `src/test/resources/simulation.conf`:

```hocon
# Default values. Override with JVM args, for example: -DbaseUrl="http://your-host.example.com"
baseUrl = "http://localhost"
baseAuthUrl = "http://localhost/auth"
wsBaseUrl = "ws://localhost/ws"
intensity = "60 rpm"
stagesNumber = 2
rampDuration = 1 second
stageDuration = 1 second
testDuration = 5 seconds
pacing = 1 second
scenarioName = "Synthetic business flow"

# The token comes from the environment and has no default: without it the test does not start.
shopToken = ${?SHOP_TOKEN}

picatinny.startup.banner.enabled = true
picatinny.diagnostics.enabled = false
```

The recording shows that an order needs the token as well. We replace `src/test/scala/org/galaxio/performance/shop/cases/OrdersActions.scala`:

```scala
package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import org.galaxio.gatling.config.SimulationConfig._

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
    .header("Authorization", s"Bearer ${getStringParam("shopToken")}")
    .body(ElFileBody("bodies/createOrder.json"))
    .asJson
    .check(
      status.is(200),
      jsonPath("$.json.orderId").is("#{orderId}"),
    )
}
```

And the customer signs in first. We replace `src/test/scala/org/galaxio/performance/shop/scenarios/OrdersScenario.scala`:

```scala
package org.galaxio.performance.shop.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.shop.cases._
import org.galaxio.performance.shop.feeders._

object OrdersScenario {
  def apply(): ScenarioBuilder = scenario("Orders Scenario")
    .feed(OrdersFeeder.orders)
    .exec(AccountActions.signIn)
    .exec(OrdersActions.searchProducts)
    .exec(OrdersActions.getOrderNumber)
    .exec(OrdersActions.createOrder)
}
```

Now we delete the recording and what we generated from it, and make sure that the token of the recording is nowhere in our code:

```bash
rm -r shop.har ../recorded
grep -r my-personal-token src || echo "no token here"
```

```text
no token here
```

## 4. Run the Test

```bash
docker network create shop
docker run -d --name shop --network shop mccutchen/go-httpbin:2.22.1
docker ps --filter name=shop --format '{{.Names}}: {{.State}}'
```

```text
shop: running
```

We give the test a token of its own, not the one of a person:

```bash
export SHOP_TOKEN=token-of-the-load-test
docker run --rm --network shop -e SHOP_TOKEN \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.11.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://shop:8080 "Gatling/testOnly org.galaxio.performance.shop.Debug"'
```

```text
> GET /bearer           |    1 |    1 |    0
> GET /get              |    1 |    1 |    0
> GET /uuid             |    1 |    1 |    0
> POST /anything/orders |    1 |    1 |    0
Global: count of failed events is less than or equal to 0.0 : true (actual : 0.0)
[info] Simulation Debug successful.
```

`-e SHOP_TOKEN` passes the variable to the container without writing its value into the command.

## 5. Clean Up

```bash
docker rm -f shop
docker network rm shop
```

## What We Have Now

Our customers sign in, search, and order, and the token of the recording is not in the project. The finished code is in [`examples/tutorials/har`](../../examples/tutorials/har): we can compare it with ours.

To give the token to a CI system, see [Run a Load Test in CI](../how-to/run-in-ci.md#3-pass-passwords-and-tokens).
