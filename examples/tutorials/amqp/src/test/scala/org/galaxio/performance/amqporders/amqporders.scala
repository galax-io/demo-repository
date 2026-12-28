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
