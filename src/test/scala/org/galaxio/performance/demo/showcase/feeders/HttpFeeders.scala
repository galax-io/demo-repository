package org.galaxio.performance.demo.showcase.feeders

import io.gatling.core.Predef._
import io.gatling.core.feeder.{BatchableFeederBuilder, Feeder}

import scala.util.Random

object HttpFeeders {

  val searchQueries: BatchableFeederBuilder[String] = csv("data/search-queries.csv").circular

  val orderPreviewData: Feeder[String] = Iterator.continually {
    val seed = Random.alphanumeric.take(8).mkString.toLowerCase

    Map(
      "customerId" -> s"customer-$seed",
      "sku"        -> s"sku-$seed",
      "quantity"   -> String.valueOf(Random.nextInt(3) + 1),
    )
  }
}
