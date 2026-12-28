# Tutorial: Load-Test RabbitMQ with `gatling-amqp-plugin`

In this tutorial we will write a load test that publishes orders to RabbitMQ, then waits for the reply to each order and checks it.

We continue in `demo-repository`, which we prepared in [Set Up the Demo Project](setup.md): the systems are running and the project is compiled. The simulations run in the Galaxio runtime image; [your own image or `sbt`](setup.md#use-your-own-tools) works as well.

## 1. Publish an Order

We put the code where every Galaxio project keeps it: the connection in the package object, requests in `cases`, the flow in `scenarios`, and the simulations next to them.

First, the connection. We create `src/test/scala/org/galaxio/performance/amqporders/amqporders.scala`:

```scala
package org.galaxio.performance

import io.gatling.core.Predef._
import io.gatling.core.protocol.Protocol
import org.galaxio.gatling.amqp.Predef._
import org.galaxio.gatling.config.SimulationConfig._

package object amqporders {

  @scala.annotation.nowarn("cat=deprecation")
  val amqpProtocol: Protocol = amqp
    .connectionFactory(
      rabbitmq
        .host(getStringParam("amqpHost"))
        .port(getIntParam("amqpPort"))
        .username(getStringParam("amqpLogin"))
        .password(getStringParam("amqpPassword"))
        .vhost("/"),
    )
    .usePersistentDeliveryMode
    .usePublisherConfirms
    .declare(queue(getStringParam("amqpQueue"), durable = true, exclusive = false, autoDelete = false))
}
```

`rabbitmq` describes the connection, and `declare` creates the queue before the first message. With `usePublisherConfirms` a request ends when RabbitMQ confirms the message. The address and the credentials come from `src/test/resources/simulation.conf`.

Newer releases of the plugin mark these calls as deprecated, and the project treats a warning as an error. `@scala.annotation.nowarn` keeps it building until the next major release replaces the calls.

Now the request. We create `src/test/scala/org/galaxio/performance/amqporders/cases/AmqpActions.scala`:

```scala
package org.galaxio.performance.amqporders.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.amqp.Predef._
import org.galaxio.gatling.config.SimulationConfig._

object AmqpActions {

  val publishOrder: ChainBuilder = exec(
    amqp("AMQP publish order").publish
      .queueExchange(getStringParam("amqpQueue"))
      .textMessage("""{"orderId": "#{orderId}", "sku": "#{sku}"}""")
      .contentType("application/json"),
  )
}
```

`publish` with `queueExchange` sends the text to the queue. The text takes the values of each user: `#{orderId}` is different for everyone.

Then the scenario. We create `src/test/scala/org/galaxio/performance/amqporders/scenarios/AmqpScenario.scala`:

```scala
package org.galaxio.performance.amqporders.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder
import org.galaxio.performance.amqporders.cases.AmqpActions

object AmqpScenario {
  def apply(): ScenarioBuilder = scenario("AMQP order flow")
    .feed(OrderFeeder.orders)
    .exec(AmqpActions.publishOrder)
}
```

`OrderFeeder` is already in the project and gives every user a new order.

And the simulation. We create `src/test/scala/org/galaxio/performance/amqporders/Debug.scala`:

```scala
package org.galaxio.performance.amqporders

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.amqporders.scenarios.AmqpScenario

class Debug extends Simulation {

  setUp(
    AmqpScenario().inject(atOnceUsers(1)),
  ).protocols(amqpProtocol)
    .maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )
}
```

`Debug` publishes one order. We run it in the Galaxio image, and `galaxio` reads the result:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DamqpHost=rabbitmq "Gatling/testOnly org.galaxio.performance.amqporders.Debug" && galaxio report gatling'
```

Near the end of the output we find our request, with the columns total, successful, and failed, then the verdict, and then the report of `galaxio`:

```text
> AMQP publish order |    1 |    1 |    0
Global: count of failed events is less than or equal to 0.0 : true (actual : 0.0)
Global: count of successful events is greater than or equal to 1.0 : true (actual : 1.0)
[info] Simulation Debug successful.
requests    1 (1 ok, 0 failed)
```

Notice what the success means here: RabbitMQ confirmed the message. It confirms a message for a queue that does not exist as well, and then drops it. To be sure that the order arrived, we need the next step.

## 2. Wait for the Reply and Check It

Services often answer through RabbitMQ: a request goes to one queue, and the reply comes to another. The plugin measures such a pair as one request. Our stand has no service that answers, so we use one queue for both, and every message is its own reply.

Now the plugin also reads, so the connection needs to know how to find a reply and how long to wait for it. We replace `src/test/scala/org/galaxio/performance/amqporders/amqporders.scala`:

```scala
package org.galaxio.performance

import io.gatling.core.Predef._
import io.gatling.core.protocol.Protocol
import org.galaxio.gatling.amqp.Predef._
import org.galaxio.gatling.config.SimulationConfig._

package object amqporders {

  @scala.annotation.nowarn("cat=deprecation")
  val amqpProtocol: Protocol = amqp
    .connectionFactory(
      rabbitmq
        .host(getStringParam("amqpHost"))
        .port(getIntParam("amqpPort"))
        .username(getStringParam("amqpLogin"))
        .password(getStringParam("amqpPassword"))
        .vhost("/"),
    )
    .matchByMessageId
    .replyTimeout(10000)
    .consumerThreadsCount(1)
    .usePersistentDeliveryMode
    .declare(queue(getStringParam("amqpQueue"), durable = true, exclusive = false, autoDelete = false))
}
```

`replyTimeout` is in milliseconds: after it the request fails.

We replace the request in `src/test/scala/org/galaxio/performance/amqporders/cases/AmqpActions.scala`:

```scala
package org.galaxio.performance.amqporders.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.amqp.Predef._
import org.galaxio.gatling.config.SimulationConfig._

object AmqpActions {

  val orderRoundTrip: ChainBuilder = exec(
    amqp("AMQP order round trip").requestReply
      .queueExchange(getStringParam("amqpQueue"))
      .replyExchange(getStringParam("amqpQueue"))
      .textMessage("""{"orderId": "#{orderId}", "sku": "#{sku}"}""")
      .contentType("application/json")
      .messageId("#{orderId}")
      .check(
        jsonPath("$.orderId").is("#{orderId}"),
        jsonPath("$.sku").is("#{sku}"),
      ),
  )
}
```

`requestReply` publishes the message and waits in the queue of `replyExchange` for the one with the same `messageId`. `check` holds ordinary Gatling checks on the reply: the order must be the one we sent.

We call the new request in `src/test/scala/org/galaxio/performance/amqporders/scenarios/AmqpScenario.scala`:

```scala
package org.galaxio.performance.amqporders.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder
import org.galaxio.performance.amqporders.cases.AmqpActions

object AmqpScenario {
  def apply(): ScenarioBuilder = scenario("AMQP order flow")
    .feed(OrderFeeder.orders)
    .exec(AmqpActions.orderRoundTrip)
}
```

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DamqpHost=rabbitmq "Gatling/testOnly org.galaxio.performance.amqporders.Debug" && galaxio report gatling'
```

```text
> AMQP order round trip |    1 |    1 |    0
Global: count of failed events is less than or equal to 0.0 : true (actual : 0.0)
Global: count of successful events is greater than or equal to 1.0 : true (actual : 1.0)
[info] Simulation Debug successful.
requests    1 (1 ok, 0 failed)
```

> **Known defect in `gatling-amqp-plugin` `1.4.0`: a lost reply.**
>
> - **Works now:** a reply that comes back very fast is sometimes missed, and the request fails with `Reply timeout`, though RabbitMQ delivered the message. In our runs it was one or two of 37 requests, and not in every run.
> - **Expected:** every reply finds its request.
> - **What to do:** run the simulation again.
> - **Fix:** [ready](https://github.com/galax-io/gatling-amqp-plugin/pull/173), comes with version `1.5.0`.

Notice that there is still one request: publishing, waiting, and checking together. If the reply does not come or a check does not hold, the request moves to the last column, and `Debug` fails.

## 3. Put It Under Load

`Debug` sends one user. For a load we write a second simulation, and the connection, the requests, and the scenario stay as they are.

We create `src/test/scala/org/galaxio/performance/amqporders/Stability.scala`:

```scala
package org.galaxio.performance.amqporders

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.amqporders.scenarios.AmqpScenario

class Stability extends Simulation {

  private val injector = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )

  Utility.banner(injector)

  setUp(
    AmqpScenario().inject(injector),
  ).protocols(amqpProtocol)
    .maxDuration(testDuration)
}
```

`intensity`, `rampDuration`, `stageDuration`, and `testDuration` come from `src/test/resources/simulation.conf`: the number of new users grows for 15 seconds to 60 per minute and stays there for 30 seconds. `Utility.banner` prints this plan at the start.

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DamqpHost=rabbitmq "Gatling/testOnly org.galaxio.performance.amqporders.Stability" && galaxio report gatling'
```

```text
> AMQP order round trip |   37 |   37 |    0
[info] Simulation Stability successful.
requests    37 (37 ok, 0 failed)
```

Notice that all users wait for replies in one queue, and each gets its own.

## What We Have Now

We have a load test of our own that publishes orders to RabbitMQ, waits for the reply to each, and checks it. The finished code is in [`examples/tutorials/amqp`](../../examples/tutorials/amqp): we can compare it with ours.

To send the load to your own system, see [Override Parameters at Runtime](../how-to/override-parameters.md). The demo project uses the same plugin in [AMQP Protocol](../reference/amqp.md), and the [documentation of `gatling-amqp-plugin`](https://github.com/galax-io/gatling-amqp-plugin) describes everything it can do.
