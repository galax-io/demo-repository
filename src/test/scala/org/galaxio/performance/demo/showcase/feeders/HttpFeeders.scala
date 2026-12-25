package org.galaxio.performance.demo.showcase.feeders

import io.gatling.core.Predef._
import io.gatling.core.feeder.BatchableFeederBuilder

object HttpFeeders {

  val searchQueries: BatchableFeederBuilder[String] = csv("data/search-queries.csv").circular
}
