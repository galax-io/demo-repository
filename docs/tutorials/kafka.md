# Tutorial: Load-Test Kafka with `gatling-kafka-plugin`

In this tutorial we will write a simulation that sends orders to Kafka, then waits for the reply to each order and checks it. Each step uses one more part of `gatling-kafka-plugin`.

We continue in the terminal where we finished [Set Up the Demo Project](setup.md): the systems are running, and the command `simulate` is defined.

## 1. Send an Order

We create the file `OrdersKafka.scala`:

```bash
cat > src/test/scala/org/galaxio/performance/tutorial/OrdersKafka.scala <<'EOF'
package org.galaxio.performance.tutorial

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig.getIntParam
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder

import scala.concurrent.duration.DurationInt

class OrdersKafka extends Simulation {

  private val broker = kafka.properties("bootstrap.servers" -> "kafka:19092", "acks" -> "1")

  private val sendOrder = kafka("send order")
    .topic("tutorial-orders")
    .send[String, String]("#{orderId}", """{"orderId": "#{orderId}", "sku": "#{sku}"}""")

  private val orders = scenario("Orders").feed(OrderFeeder.orders).exec(sendOrder)

  setUp(orders.inject(rampUsers(getIntParam("users", 1)).during(10.seconds))).protocols(broker)
    .assertions(global.failedRequests.count.is(0))
}
EOF
```

The plugin gives us two things here:

- `kafka.properties` takes the settings of the Kafka producer under their usual names.
- `topic` with `send` sends one message: first the key, then the value. Both take `#{orderId}` from the session of the user.

We run it:

```bash
simulate OrdersKafka
```

Near the end of the output we find our request, with the columns total, successful, and failed, and then the verdict:

```text
> send order |    1 |    1 |    0
Global: count of failed events is 0.0 : true (actual : 0.0)
```

Notice what is measured: the time until Kafka confirms the message.

## 2. Wait for the Reply and Check It

Services often answer through Kafka: a request goes to one topic, and the reply comes to another. The plugin measures such a pair as one request. Our stand has no service that answers, so we use one topic for both, and every message is its own reply. This is the whole file again:

```bash
cat > src/test/scala/org/galaxio/performance/tutorial/OrdersKafka.scala <<'EOF'
package org.galaxio.performance.tutorial

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig.getIntParam
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder

import scala.concurrent.duration.DurationInt

class OrdersKafka extends Simulation {

  private val broker = kafka
    .producerSettings("bootstrap.servers" -> "kafka:19092", "acks" -> "1")
    .consumeSettings("bootstrap.servers" -> "kafka:19092", "auto.offset.reset" -> "latest")
    .timeout(10.seconds)

  private val orderReply = kafka("order and reply").requestReply
    .requestTopic("tutorial-orders")
    .replyTopic("tutorial-orders")
    .send[String, String]("#{orderId}", """{"orderId": "#{orderId}", "sku": "#{sku}"}""")
    .check(jsonPath("$.sku").is("#{sku}"))

  private val orders = scenario("Orders").feed(OrderFeeder.orders).exec(orderReply)

  setUp(orders.inject(rampUsers(getIntParam("users", 1)).during(10.seconds))).protocols(broker)
    .assertions(global.failedRequests.count.is(0))
}
EOF
```

- `producerSettings` and `consumeSettings` configure the two sides, because now the plugin also reads.
- `timeout` says how long to wait for a reply before the request fails.
- `requestReply` sends the message and finds its reply by the key.
- `check` is an ordinary Gatling check on the reply: the article number must be the one we sent.

```bash
simulate OrdersKafka
```

```text
> order and reply |    1 |    1 |    0
Global: count of failed events is 0.0 : true (actual : 0.0)
```

Notice that there is still one request: sending, waiting, and checking together. If the reply does not come or a check does not hold, the request moves to the last column, and the verdict becomes `false`.

## 3. Add Users

`getIntParam("users", 1)` reads the number of users from the command line, so we change the load without touching the code. We send 50 users in 10 seconds:

```bash
simulate OrdersKafka -Dusers=50
```

```text
> order and reply |   50 |   50 |    0
Global: count of failed events is 0.0 : true (actual : 0.0)
```

Notice that 50 users wait for replies in one topic, and each gets its own: the key is the `orderId`, which is different for everyone.

## What We Have Now

We have a simulation of our own that sends orders to Kafka, waits for the reply to each, and checks it.

In a real project we split such a file into protocols, requests, and scenarios, as in [Project Layout](../reference/project-layout.md). See [Kafka Protocol](../reference/kafka.md) for the same plugin there, and the [documentation of `gatling-kafka-plugin`](https://github.com/galax-io/gatling-kafka-plugin) for everything it can do.
