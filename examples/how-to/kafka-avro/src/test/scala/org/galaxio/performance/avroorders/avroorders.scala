package org.galaxio.performance

import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.producer.ProducerConfig
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.kafka.Predef._
import org.galaxio.gatling.kafka.protocol.KafkaProtocolBuilder

import scala.concurrent.duration.DurationInt

package object avroorders {

  @scala.annotation.nowarn("cat=deprecation")
  val kafkaProtocol: KafkaProtocolBuilder = kafka
    .producerSettings(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG -> getStringParam("kafkaUrl"))
    .consumeSettings(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG -> getStringParam("kafkaUrl"))
    .timeout(10.seconds)
}
