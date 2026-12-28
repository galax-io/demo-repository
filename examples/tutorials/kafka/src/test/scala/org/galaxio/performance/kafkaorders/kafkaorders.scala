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
