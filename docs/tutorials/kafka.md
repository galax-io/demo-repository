# Tutorial: Load-Test Kafka with `gatling-kafka-plugin`

In this tutorial we will write a load test that sends orders to Kafka, then waits for the reply to each order and checks it.

We continue in `demo-repository`, which we prepared in [Set Up the Demo Project](setup.md): the systems are running and the project is compiled. The simulations run in the Galaxio runtime image; [your own image or `sbt`](setup.md#use-your-own-tools) works as well.

## 1. Send an Order

We put the code where every Galaxio project keeps it: the connection in the package object, requests in `cases`, the flow in `scenarios`, and the simulations next to them.

First, the connection. We create `src/test/scala/org/galaxio/performance/kafkaorders/kafkaorders.scala`:

```scala
package org.galaxio.performance

import io.gatling.core.Predef._
import io.gatling.core.protocol.Protocol
import org.apache.kafka.clients.producer.ProducerConfig
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.kafka.Predef._

package object kafkaorders {

  @scala.annotation.nowarn("cat=deprecation")
  val kafkaProtocol: Protocol = kafka
    .properties(
      Map(
        ProducerConfig.ACKS_CONFIG              -> "1",
        ProducerConfig.BOOTSTRAP_SERVERS_CONFIG -> getStringParam("kafkaUrl"),
      ),
    )
}
```

`properties` takes the settings of the Kafka producer. The address is the parameter `kafkaUrl`: its default is in `src/test/resources/simulation.conf`, and `-DkafkaUrl` replaces it.

Newer releases of the plugin mark these calls as deprecated, and the project treats a warning as an error. `@scala.annotation.nowarn` keeps it building until the next major release replaces the calls.

Now the request. We create `src/test/scala/org/galaxio/performance/kafkaorders/cases/KafkaActions.scala`:

```scala
package org.galaxio.performance.kafkaorders.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.kafka.Predef._

@scala.annotation.nowarn("cat=deprecation")
object KafkaActions {

  val sendOrder: ChainBuilder = exec(
    kafka("Kafka send order")
      .topic(getStringParam("kafkaTopic"))
      .send[String, String]("#{orderId}", """{"orderId": "#{orderId}", "sku": "#{sku}"}"""),
  )
}
```

`topic` with `send` sends one message: first the key, then the value. Both take the values of each user: `#{orderId}` is different for everyone.

Then the scenario. We create `src/test/scala/org/galaxio/performance/kafkaorders/scenarios/KafkaScenario.scala`:

```scala
package org.galaxio.performance.kafkaorders.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder
import org.galaxio.performance.kafkaorders.cases.KafkaActions

object KafkaScenario {
  def apply(): ScenarioBuilder = scenario("Kafka order flow")
    .feed(OrderFeeder.orders)
    .exec(KafkaActions.sendOrder)
}
```

`OrderFeeder` is already in the project and gives every user a new order.

And the simulation. We create `src/test/scala/org/galaxio/performance/kafkaorders/Debug.scala`:

```scala
package org.galaxio.performance.kafkaorders

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.kafkaorders.scenarios.KafkaScenario

class Debug extends Simulation {

  setUp(
    KafkaScenario().inject(atOnceUsers(1)),
  ).protocols(kafkaProtocol)
    .maxDuration(testDuration)
    .assertions(
      global.failedRequests.count.lte(0),
      global.successfulRequests.count.gte(1),
    )
}
```

`Debug` sends one order. We run it in the Galaxio image, and `galaxio` reads the result:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DkafkaUrl=kafka:19092 "Gatling/testOnly org.galaxio.performance.kafkaorders.Debug" && galaxio report gatling'
```

Near the end of the output we find our request, with the columns total, successful, and failed, then the verdict, and then the report of `galaxio`:

```text
> Kafka send order |    1 |    1 |    0
Global: count of failed events is less than or equal to 0.0 : true (actual : 0.0)
Global: count of successful events is greater than or equal to 1.0 : true (actual : 1.0)
[info] Simulation Debug successful.
requests    1 (1 ok, 0 failed)
```

Notice what is measured: the time until Kafka confirms the message.

## 2. Wait for the Reply and Check It

Services often answer through Kafka: a request goes to one topic, and the reply comes to another. The plugin measures such a pair as one request. In our stand, `order-service` plays such a service: it takes every order from the topic `orders.in` and answers in `orders.out` with the same key and value. It started together with the other systems in the setup.

Now the plugin also reads, so the connection needs the settings of a consumer. We replace `src/test/scala/org/galaxio/performance/kafkaorders/kafkaorders.scala`:

```scala
package org.galaxio.performance

import io.gatling.core.Predef._
import io.gatling.core.protocol.Protocol
import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.producer.ProducerConfig
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.kafka.Predef._

import scala.concurrent.duration.DurationInt

package object kafkaorders {

  @scala.annotation.nowarn("cat=deprecation")
  val kafkaProtocol: Protocol = kafka
    .producerSettings(
      Map(
        ProducerConfig.ACKS_CONFIG              -> "1",
        ProducerConfig.BOOTSTRAP_SERVERS_CONFIG -> getStringParam("kafkaUrl"),
      ),
    )
    .consumeSettings(
      Map(
        ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG -> getStringParam("kafkaUrl"),
        ConsumerConfig.AUTO_OFFSET_RESET_CONFIG -> "latest",
      ),
    )
    .timeout(10.seconds)
}
```

`timeout` says how long to wait for a reply before the request fails.

We replace the request in `src/test/scala/org/galaxio/performance/kafkaorders/cases/KafkaActions.scala`:

```scala
package org.galaxio.performance.kafkaorders.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.kafka.Predef._

@scala.annotation.nowarn("cat=deprecation")
object KafkaActions {

  val orderRoundTrip: ChainBuilder = exec(
    kafka("Kafka order round trip").requestReply
      .requestTopic("orders.in")
      .replyTopic("orders.out")
      .send[String, String]("#{orderId}", """{"orderId": "#{orderId}", "sku": "#{sku}"}""")
      .check(
        jsonPath("$.orderId").is("#{orderId}"),
        jsonPath("$.sku").is("#{sku}"),
      ),
  )
}
```

`requestReply` sends the message to `requestTopic` and finds its reply in `replyTopic` by the key. The two topics belong to the service, so we write their names in the code; for your service, change them there. `check` holds ordinary Gatling checks on the reply: the order must be the one we sent.

We call the new request in `src/test/scala/org/galaxio/performance/kafkaorders/scenarios/KafkaScenario.scala`:

```scala
package org.galaxio.performance.kafkaorders.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder
import org.galaxio.performance.kafkaorders.cases.KafkaActions

object KafkaScenario {
  def apply(): ScenarioBuilder = scenario("Kafka order flow")
    .feed(OrderFeeder.orders)
    .exec(KafkaActions.orderRoundTrip)
}
```

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DkafkaUrl=kafka:19092 "Gatling/testOnly org.galaxio.performance.kafkaorders.Debug" && galaxio report gatling'
```

```text
> Kafka order round trip |    1 |    1 |    0
Global: count of failed events is less than or equal to 0.0 : true (actual : 0.0)
Global: count of successful events is greater than or equal to 1.0 : true (actual : 1.0)
[info] Simulation Debug successful.
requests    1 (1 ok, 0 failed)
```

Notice that there is still one request: sending, waiting for the service, and checking together. If the reply does not come or a check does not hold, the request moves to the last column, and `Debug` fails.

## 3. Put It Under Load

`Debug` sends one user. For a load we write a second simulation, and the connection, the requests, and the scenario stay as they are.

We create `src/test/scala/org/galaxio/performance/kafkaorders/Stability.scala`:

```scala
package org.galaxio.performance.kafkaorders

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.kafkaorders.scenarios.KafkaScenario

class Stability extends Simulation {

  private val injector = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )

  Utility.banner(injector)

  setUp(
    KafkaScenario().inject(injector),
  ).protocols(kafkaProtocol)
    .maxDuration(testDuration)
}
```

`intensity`, `rampDuration`, `stageDuration`, and `testDuration` come from `src/test/resources/simulation.conf`: the number of new users grows for 15 seconds to 60 per minute and stays there for 30 seconds. `Utility.banner` prints this plan at the start.

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DkafkaUrl=kafka:19092 "Gatling/testOnly org.galaxio.performance.kafkaorders.Stability" && galaxio report gatling'
```

```text
> Kafka order round trip |   37 |   37 |    0
[info] Simulation Stability successful.
requests    37 (37 ok, 0 failed)
```

Notice that all users wait for replies in one topic, `orders.out`, and each gets its own: the key is the `orderId`, which is different for everyone.

## What We Have Now

We have a load test of our own that sends orders to Kafka, waits for the reply to each, and checks it. The finished code is in [`examples/tutorials/kafka`](../../examples/tutorials/kafka): we can compare it with ours.

If your service matches a reply by something other than the key, see [How to Match Kafka Replies to Requests](../how-to/kafka-replies.md). For Avro, see [How to Send Avro Messages with a Schema Registry](../how-to/kafka-avro.md).

To send the load to your own system, see [Override Parameters at Runtime](../how-to/override-parameters.md). The demo project uses the same plugin in [Kafka Protocol](../reference/kafka.md), and the [documentation of `gatling-kafka-plugin`](https://github.com/galax-io/gatling-kafka-plugin) describes everything it can do.
