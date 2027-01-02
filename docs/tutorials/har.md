# Tutorial: Add a Browser Recording to a Load Test

In this tutorial we will take a recording of a browser, a HAR file, and add what it shows to our load test: customers who sign in. A recording also holds things that must not get into a repository, and we will keep them out.

We continue where [Turn a Postman Collection into a Load Test](postman.md) ended: we are in the directory `postman-tests`. This lesson needs `galaxio` `0.27.0` or newer; `galaxio update` installs the latest. The test runs in the Galaxio runtime image; [your own image](first-report.md#4-run-the-test) works as well.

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
grep -ci authorization shop.har
```

```text
2
```

We search without regard to case, because over HTTP/2 a browser writes `authorization` in lower case.

Chrome 130 and newer leave the `Authorization` and `Cookie` headers out of a HAR unless you ask for them. From such a file `galaxio` cannot know that the site signs in: it writes no `AuthActions`, and the service rejects the requests of the test. To keep the headers, turn on **Settings > Preferences > Network > Allow to generate HAR with sensitive data** in the developer tools, then hold the export button of the **Network** panel and choose **Export HAR (with sensitive data)**. A plain click still leaves them out. Passwords in the body of a request are there either way. `galaxio` keeps the secrets it recognizes out of the code, but not all of them: a password in a plain text or XML body, a one-time code, or a token in the path of an address is copied as it is. Read what you take from the generated files before you commit it.

## 2. Generate the Requests

We have a project already, so we generate into a separate directory, without `--init`, and take from there what we need:

```bash
galaxio generate har --from ./shop.har --dest ../recorded --package org.galaxio.performance.shop
cat ../recorded/cases/ShopActions.scala
```

```text
warning: the authorization needs gatling-picatinny and these lines in simulation.conf: token = ${?TOKEN}; picatinny.redaction.additionalSensitiveKeys = ${?picatinny.redaction.additionalSensitiveKeys} ["token"]
  val getBearer = http("GET /bearer")
    .get("/bearer")
    .header("Accept", "#{accept}")
    .header("Authorization", "Bearer #{token}")
    .check(status is 200)

  val postAnythingOrders = http("POST /anything/orders")
    .post("/anything/orders")
    .header("Content-Type", "application/json")
    .header("Authorization", "Bearer #{token}")
    .body(ElFileBody("bodies/postAnythingOrders.json"))
    .asJson
    .check(status is 200)
```

Notice two things. The picture is not here: `galaxio` leaves out images, styles, scripts, and fonts, unless we add `--include-static`. And the token is not here either. `galaxio` left a variable in its place, and wrote a file that gives the variable its value:

```bash
cat ../recorded/cases/AuthActions.scala
```

```text
  private val token = getStringParam("token")

  // Put your own way of getting a token here.
  val authorize = exec(
    _.setAll(
      "token" -> token,
    ),
  )
```

If we wrote a token into the code and committed it, everybody with access to the repository could use the account. `getStringParam` reads the parameter `token` of the configuration instead, so the token comes from outside. We generated without `--init`, so `galaxio` warns us what the project needs.

## 3. Pass the Token

We take `AuthActions` over as it is. It is the one place of the project where authorization comes in: a test that has to get a token from a sign-in service does it there. We create `src/test/scala/org/galaxio/performance/shop/cases/AuthActions.scala`:

```scala
package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig.getStringParam

object AuthActions {

  private val token = getStringParam("token")

  // Put your own way of getting a token here.
  val authorize = exec(
    _.setAll(
      "token" -> token,
    ),
  )
}
```

The request for signing in is new for us, so we take it over too. We create `src/test/scala/org/galaxio/performance/shop/cases/AccountActions.scala`:

```scala
package org.galaxio.performance.shop.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._

object AccountActions {

  val signIn = http("GET /bearer")
    .get("/bearer")
    .header("Authorization", "Bearer #{token}")
    .check(
      status.is(200),
      jsonPath("$.authenticated").is("true"),
    )
}
```

The parameter `token` gets its value from the environment. We add the two lines that the warning named; the second has Picatinny treat the value as a secret when it prints the configuration. We replace `src/test/resources/simulation.conf`:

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
token = ${?TOKEN}
picatinny.redaction.additionalSensitiveKeys = ${?picatinny.redaction.additionalSensitiveKeys} ["token"]

picatinny.startup.banner.enabled = true
picatinny.diagnostics.enabled = false
```

The recording shows that an order needs the token as well. We replace `src/test/scala/org/galaxio/performance/shop/cases/OrdersActions.scala`:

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
    .header("Authorization", "Bearer #{token}")
    .body(ElFileBody("bodies/createOrder.json"))
    .asJson
    .check(
      status.is(200),
      jsonPath("$.json.orderId").is("#{orderId}"),
    )
}
```

And the customer gets the token and signs in first. We replace `src/test/scala/org/galaxio/performance/shop/scenarios/OrdersScenario.scala`:

```scala
package org.galaxio.performance.shop.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.shop.cases._
import org.galaxio.performance.shop.feeders._

object OrdersScenario {
  def apply(): ScenarioBuilder = scenario("Orders Scenario")
    .feed(OrdersFeeder.orders)
    .exec(AuthActions.authorize)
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
export TOKEN=token-of-the-load-test
docker run --rm --network shop -e TOKEN \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.12.0 \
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

`-e TOKEN` passes the variable to the container without writing its value into the command.

## 5. Clean Up

```bash
docker rm -f shop
docker network rm shop
```

## What We Have Now

Our customers sign in, search, and order, and the token of the recording is not in the project. The finished code is in [`examples/tutorials/har`](../../examples/tutorials/har): we can compare it with ours.

To give the token to a CI system, see [Run a Load Test in CI](../how-to/run-in-ci.md#3-pass-passwords-and-tokens).
