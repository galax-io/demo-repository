# How to Match Kafka Replies to Requests

Use this guide when your service answers through Kafka and the test must know which reply belongs to which request. Choose the way by what your service sends back:

| Your service | Match by | In the protocol |
| --- | --- | --- |
| returns the key of the request | key | nothing, this is the default |
| changes the key but returns the same value | value | `.matchByValue` |
| returns an id in a header, or in a field of the message | your own rule | `.matchByMessage(...)` |
| does not answer | no matching | `topic(...)` instead of `requestReply` |

You need the demo project with its systems running: [Set Up the Demo Project](../tutorials/setup.md). The simulations run in the Galaxio runtime image; [your own image or `sbt`](../tutorials/setup.md#use-your-own-tools) works as well. The stand has a service, `order-service`, that takes orders from `orders.in` and answers in `orders.out` with the same key, value, and headers, so every way works with it.

## Set Up the Connection

The way of matching belongs to the protocol, so each way is a protocol of its own. Create `src/test/scala/org/galaxio/performance/kafkareplies/kafkareplies.scala`:

```scala
package org.galaxio.performance

import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.producer.ProducerConfig
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.gatling.kafka.protocol.KafkaProtocolBuilder
import org.galaxio.gatling.kafka.request.KafkaProtocolMessage

import scala.concurrent.duration.DurationInt

package object kafkareplies {

  @scala.annotation.nowarn("cat=deprecation")
  val matchByKey: KafkaProtocolBuilder = kafka
    .producerSettings(
      ProducerConfig.BOOTSTRAP_SERVERS_CONFIG -> getStringParam("kafkaUrl"),
      ProducerConfig.ACKS_CONFIG              -> "all",
    )
    .consumeSettings(
      ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG -> getStringParam("kafkaUrl"),
    )
    .timeout(10.seconds)

  @scala.annotation.nowarn("cat=deprecation")
  val matchByValue: KafkaProtocolBuilder = matchByKey.matchByValue

  @scala.annotation.nowarn("cat=deprecation")
  private val correlationId: KafkaProtocolMessage => Array[Byte] =
    _.headers.flatMap(headers => Option(headers.lastHeader("correlation-id"))).map(_.value).orNull

  @scala.annotation.nowarn("cat=deprecation")
  val matchByHeader: KafkaProtocolBuilder = matchByKey.matchByMessage(correlationId)
}
```

Newer releases of the plugin mark these calls as deprecated, and the project treats a warning as an error. `@scala.annotation.nowarn` keeps it building until the next major release replaces the calls.

Set `timeout` a little above the slowest answer you accept: a reply that comes later counts as a failed request.

Keep only the ways that you need. The plugin applies the rule of `matchByMessage` to the request and to the reply, so both must carry the id. If the id is in the body of the message, take it out of `_.value` instead of the headers. Return `null` when there is no id.

## Match by Key

Use a key that is different for every request, or two users will get each other's replies. Create `src/test/scala/org/galaxio/performance/kafkareplies/cases/ReplyByKey.scala`:

```scala
package org.galaxio.performance.kafkareplies.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.kafka.Predef._

@scala.annotation.nowarn("cat=deprecation")
object ReplyByKey {

  val sendOrder: ChainBuilder = exec(
    kafka("Reply by key").requestReply
      .requestTopic("orders.in")
      .replyTopic("orders.out")
      .send[String, String]("#{orderId}", """{"sku": "#{sku}"}""")
      .check(jsonPath("$.sku").is("#{sku}")),
  )
}
```

## Match by Value

Here the key is the customer, who may have many orders, so the key cannot tell the replies apart. The value can. Create `src/test/scala/org/galaxio/performance/kafkareplies/cases/ReplyByValue.scala`:

```scala
package org.galaxio.performance.kafkareplies.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.kafka.Predef._

@scala.annotation.nowarn("cat=deprecation")
object ReplyByValue {

  val sendOrder: ChainBuilder = exec(
    kafka("Reply by value").requestReply
      .requestTopic("orders.in")
      .replyTopic("orders.out")
      .send[String, String]("#{customerId}", "#{orderId}")
      .check(bodyString.is("#{orderId}")),
  )
}
```

## Match by a Header

The usual way when the service answers with a new body and passes a correlation id along. Create `src/test/scala/org/galaxio/performance/kafkareplies/cases/ReplyByHeader.scala`:

```scala
package org.galaxio.performance.kafkareplies.cases

import io.gatling.core.Predef._
import io.gatling.core.session.Expression
import io.gatling.core.structure.ChainBuilder
import org.apache.kafka.common.header.Headers
import org.apache.kafka.common.header.internals.RecordHeaders
import org.galaxio.gatling.kafka.Predef._

@scala.annotation.nowarn("cat=deprecation")
object ReplyByHeader {

  private val headers: Expression[Headers] =
    session => session("orderId").validate[String].map(id => new RecordHeaders().add("correlation-id", id.getBytes))

  val sendOrder: ChainBuilder = exec(
    kafka("Reply by header").requestReply
      .requestTopic("orders.in")
      .replyTopic("orders.out")
      .send[String, String]("#{customerId}", """{"sku": "#{sku}"}""", headers)
      .check(jsonPath("$.sku").is("#{sku}")),
  )
}
```

## Send without Waiting

If nobody answers, measure only the sending: the request ends when Kafka confirms the message. With `acks` set to `all`, as above, that is when all replicas in sync have it. Create `src/test/scala/org/galaxio/performance/kafkareplies/cases/NoReply.scala`:

```scala
package org.galaxio.performance.kafkareplies.cases

import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.kafka.Predef._

@scala.annotation.nowarn("cat=deprecation")
object NoReply {

  val sendOrder: ChainBuilder = exec(
    kafka("No reply")
      .topic("orders.events")
      .send[String, String]("#{orderId}", """{"sku": "#{sku}"}"""),
  )
}
```

## Run It

Create `src/test/scala/org/galaxio/performance/kafkareplies/scenarios/ReplyScenarios.scala`:

```scala
package org.galaxio.performance.kafkareplies.scenarios

import io.gatling.core.Predef._
import io.gatling.core.structure.ScenarioBuilder
import org.galaxio.performance.demo.showcase.feeders.OrderFeeder
import org.galaxio.performance.kafkareplies.cases._

object ReplyScenarios {
  val byKey: ScenarioBuilder    = scenario("By key").feed(OrderFeeder.orders).exec(ReplyByKey.sendOrder)
  val byValue: ScenarioBuilder  = scenario("By value").feed(OrderFeeder.orders).exec(ReplyByValue.sendOrder)
  val byHeader: ScenarioBuilder = scenario("By header").feed(OrderFeeder.orders).exec(ReplyByHeader.sendOrder)
  val noReply: ScenarioBuilder  = scenario("No reply").feed(OrderFeeder.orders).exec(NoReply.sendOrder)
}
```

Give each scenario the protocol that it needs. Create `src/test/scala/org/galaxio/performance/kafkareplies/Debug.scala`:

```scala
package org.galaxio.performance.kafkareplies

import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.performance.kafkareplies.scenarios.ReplyScenarios

class Debug extends Simulation {

  setUp(
    ReplyScenarios.byKey.inject(atOnceUsers(5)).protocols(matchByKey),
    ReplyScenarios.byValue.inject(atOnceUsers(5)).protocols(matchByValue),
    ReplyScenarios.byHeader.inject(atOnceUsers(5)).protocols(matchByHeader),
    ReplyScenarios.noReply.inject(atOnceUsers(5)).protocols(matchByKey),
  ).maxDuration(testDuration)
    .assertions(global.failedRequests.count.is(0))
}
```

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DkafkaUrl=kafka:19092 "Gatling/testOnly org.galaxio.performance.kafkareplies.Debug" && galaxio report gatling'
```

```text
> Reply by key    |    5 |    5 |    0
> Reply by value  |    5 |    5 |    0
> Reply by header |    5 |    5 |    0
> No reply        |    5 |    5 |    0
[info] Simulation Debug successful.
```

## If a Request Fails

| Error in the report | What to check |
| --- | --- |
| `Reply timeout after ... ms` | the service did not answer in time, answers in another topic, or changes what you match by |
| `Cannot correlate a reply` | the request has nothing to match by: no key, or no header |
| `Timed out waiting for consumer assignment` | `timeout` is too short for the first connection to Kafka |

The finished code is in [`examples/how-to/kafka-replies`](../../examples/how-to/kafka-replies). To send Avro, see [How to Send Avro Messages with a Schema Registry](kafka-avro.md). All settings are in the [documentation of `gatling-kafka-plugin`](https://github.com/galax-io/gatling-kafka-plugin/blob/main/docs/how-to/request-reply-and-correlation.md).
