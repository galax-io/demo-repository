# Tutorial: Load-Test RabbitMQ with `gatling-amqp-plugin`

In this tutorial we will write a simulation that publishes orders to RabbitMQ, then waits for the reply to each order and checks it. Each step uses one more part of `gatling-amqp-plugin`.

We continue in the terminal where we finished [Set Up the Demo Project](setup.md): the systems are running, and the command `simulate` is defined.

## 1. Publish an Order

We create the file `OrdersAmqp.scala`:

```bash
cat > src/test/scala/org/galaxio/performance/tutorial/OrdersAmqp.scala <<'EOF'
package org.galaxio.performance.tutorial

import io.gatling.core.Predef._
import org.galaxio.gatling.amqp.Predef._
import org.galaxio.gatling.config.SimulationConfig.getIntParam
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder

import scala.concurrent.duration.DurationInt

class OrdersAmqp extends Simulation {

  private val broker = amqp
    .connectionFactory(rabbitmq.host("rabbitmq").port(5672).username("guest").password("guest").vhost("/"))
    .declare(queue("tutorial-orders", durable = true, exclusive = false, autoDelete = false))
    .usePublisherConfirms

  private val publishOrder = amqp("publish order").publish
    .queueExchange("tutorial-orders")
    .textMessage("""{"orderId": "#{orderId}", "sku": "#{sku}"}""")
    .contentType("application/json")

  private val orders = scenario("Orders").feed(OrderFeeder.orders).exec(publishOrder)

  setUp(orders.inject(rampUsers(getIntParam("users", 1)).during(10.seconds))).protocols(broker)
    .assertions(global.failedRequests.count.is(0))
}
EOF
```

The plugin gives us four things here:

- `rabbitmq` describes the connection.
- `declare` creates the queue before the first message.
- `usePublisherConfirms` waits until RabbitMQ confirms the message.
- `publish` with `queueExchange` and `textMessage` sends a text to the queue. The text takes `#{orderId}` from the session of the user.

We run it:

```bash
simulate OrdersAmqp
```

Near the end of the output we find our request, with the columns total, successful, and failed, and then the verdict:

```text
> publish order |    1 |    1 |    0
Global: count of failed events is 0.0 : true (actual : 0.0)
```

Notice that the name in the report is the one we gave to `amqp(...)`.

## 2. Wait for the Reply and Check It

Services often answer through RabbitMQ: a request goes to one queue, and the reply comes to another. The plugin measures such a pair as one request. Our stand has no service that answers, so we use one queue for both, and every message is its own reply. This is the whole file again:

```bash
cat > src/test/scala/org/galaxio/performance/tutorial/OrdersAmqp.scala <<'EOF'
package org.galaxio.performance.tutorial

import io.gatling.core.Predef._
import org.galaxio.gatling.amqp.Predef._
import org.galaxio.gatling.config.SimulationConfig.getIntParam
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder

import scala.concurrent.duration.DurationInt

class OrdersAmqp extends Simulation {

  private val broker = amqp
    .connectionFactory(rabbitmq.host("rabbitmq").port(5672).username("guest").password("guest").vhost("/"))
    .declare(queue("tutorial-orders", durable = true, exclusive = false, autoDelete = false))
    .matchByMessageId
    .replyTimeout(10000)

  private val orderReply = amqp("order and reply").requestReply
    .queueExchange("tutorial-orders")
    .replyExchange("tutorial-orders")
    .textMessage("""{"orderId": "#{orderId}", "sku": "#{sku}"}""")
    .contentType("application/json")
    .messageId("#{orderId}")
    .check(jsonPath("$.sku").is("#{sku}"))

  private val orders = scenario("Orders").feed(OrderFeeder.orders).exec(orderReply)

  setUp(orders.inject(rampUsers(getIntParam("users", 1)).during(10.seconds))).protocols(broker)
    .assertions(global.failedRequests.count.is(0))
}
EOF
```

- `requestReply` publishes the message and waits for its reply in the queue of `replyExchange`.
- `matchByMessageId` finds the reply by the `messageId`, which we set to the `orderId`.
- `replyTimeout` says how many milliseconds to wait before the request fails.
- `check` is an ordinary Gatling check on the reply: the article number must be the one we sent.

```bash
simulate OrdersAmqp
```

```text
> order and reply |    1 |    1 |    0
Global: count of failed events is 0.0 : true (actual : 0.0)
```

Notice that there is still one request: publishing, waiting, and checking together. If the reply does not come or a check does not hold, the request moves to the last column, and the verdict becomes `false`.

## 3. Add Users

`getIntParam("users", 1)` reads the number of users from the command line, so we change the load without touching the code. We send 50 users in 10 seconds:

```bash
simulate OrdersAmqp -Dusers=50
```

```text
> order and reply |   50 |   50 |    0
Global: count of failed events is 0.0 : true (actual : 0.0)
```

Notice that 50 users wait for replies in one queue, and each gets its own. If one request failed with `Reply timeout`, see [Reply Timeout in RabbitMQ](../how-to/troubleshoot.md#reply-timeout-in-rabbitmq).

## What We Have Now

We have a simulation of our own that publishes orders to RabbitMQ, waits for the reply to each, and checks it.

In a real project we split such a file into protocols, requests, and scenarios, as in [Project Layout](../reference/project-layout.md). See [AMQP Protocol](../reference/amqp.md) for the same plugin there, and the [documentation of `gatling-amqp-plugin`](https://github.com/galax-io/gatling-amqp-plugin) for everything it can do.
