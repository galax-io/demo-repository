package org.galaxio.performance.avroorders

import org.apache.avro.Schema
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.kafka.Predef._

import java.io.File
import scala.jdk.CollectionConverters._

@scala.annotation.nowarn("cat=deprecation")
object OrderAvro {

  val topic: String = "myTopic.avro"

  val schema: Schema = new Schema.Parser().parse(new File(getStringParam("orderSchema")))

  avroSerde.configure(
    Map(
      "schema.registry.url"   -> getStringParam("schemaRegistryUrl"),
      "auto.register.schemas" -> "false",
    ).asJava,
    false,
  )
}
