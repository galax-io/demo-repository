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
