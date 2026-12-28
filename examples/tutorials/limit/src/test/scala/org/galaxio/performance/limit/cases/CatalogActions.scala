package org.galaxio.performance.limit.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._
import io.gatling.http.request.builder.HttpRequestBuilder

object CatalogActions {

  val getProduct: HttpRequestBuilder = http("Get product")
    .get("/products/#{productId}")
    .check(status.is(200))
    .check(jsonPath("$.id").is("#{productId}"))
}
