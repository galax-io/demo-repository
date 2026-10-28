package org.galaxio.performance.demo.showcase.cases

import io.gatling.core.Predef._
import io.gatling.http.Predef._

object HttpActions {

  val fetchReferencePayload = exec(
    http("GET /json")
      .get("/json")
      .check(status.is(200))
      .check(jsonPath("$.slideshow.title").is("Sample Slide Show"))
      .check(jsonPath("$.slideshow.author").saveAs("slideshowAuthor")),
  )

  val searchCatalog = exec(
    http("GET /get")
      .get("/get")
      .queryParam("query", "#{query}")
      .queryParam("page", "#{page}")
      .queryParam("requestName", "#{requestName}")
      .check(status.is(200))
      .check(jsonPath("$.args.query[0]").is("#{query}"))
      .check(jsonPath("$.args.page[0]").is("#{page}"))
      .check(jsonPath("$.args.requestName[0]").is("#{requestName}")),
  )

  val inspectHeaders = exec(
    http("GET /headers")
      .get("/headers")
      .check(status.is(200))
      .check(jsonPath("$.headers.Host").exists),
  )

  val previewOrder = exec(
    http("POST /anything/orders/preview")
      .post("/anything/orders/preview")
      .body(
        StringBody(
          """{
            |  "customerId": "#{customerId}",
            |  "channel": "performance-demo",
            |  "items": [
            |    {
            |      "sku": "#{sku}",
            |      "quantity": #{quantity}
            |    }
            |  ],
            |  "searchContext": {
            |    "query": "#{query}",
            |    "page": "#{page}"
            |  }
            |}""".stripMargin,
        ),
      )
      .asJson
      .check(status.is(200))
      .check(jsonPath("$.json.customerId").is("#{customerId}"))
      .check(jsonPath("$.json.items[0].sku").is("#{sku}"))
      .check(jsonPath("$.json.searchContext.query").is("#{query}")),
  )

  val checkStatus = exec(
    http("GET /status/200")
      .get("/status/200")
      .check(status.is(200)),
  )

  val checkDelayedResponse = exec(
    http("GET /delay/1")
      .get("/delay/1")
      .check(status.is(200))
      .check(responseTimeInMillis.lte(2000)),
  )
}
