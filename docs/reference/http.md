# Reference: HTTP Protocol

The default `http` protocol targets `go-httpbin` (`mccutchen/go-httpbin:2.22.1`) started without any Compose profile on `127.0.0.1:8080`.

## Protocol Definition

Source: [src/test/scala/org/galaxio/performance/demo/showcase/showcase.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/showcase.scala)

```scala
  lazy val httpProtocol: Protocol = http
    .baseUrl(baseUrl)
    .acceptHeader("application/json, text/html;q=0.9,*/*;q=0.8")
    .contentTypeHeader("application/json")
    .userAgentHeader("galaxio-gatling-demo")
    .disableFollowRedirect
```

## Scenario Flow

Each virtual user runs:

1. `GET /json` (once)
2. `GET /get` and `GET /headers` (twice, drawing a fresh CSV row each iteration)
3. `POST /anything/orders/preview` (once — `Debug` check request)
4. `GET /status/200` (once)

Source: [src/test/scala/org/galaxio/performance/demo/showcase/scenarios/HttpScenario.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/scenarios/HttpScenario.scala)

```scala
  val scn: ScenarioBuilder = scenario(scenarioName)
    .feed(HttpFeeders.searchQueries)
    .feed(OrderFeeder.orders)
    .exec(HttpActions.fetchReferencePayload)
    .pause(pacing)
    .repeat(2) {
      feed(HttpFeeders.searchQueries)
        .exec(HttpActions.searchCatalog)
        .pause(pacing)
        .exec(HttpActions.inspectHeaders)
        .pause(pacing)
    }
    .exec(HttpActions.previewOrder)
    .pause(pacing)
    .exec(HttpActions.checkStatus)
```

## Parameters

| Property | Default | Compose network |
| --- | --- | --- |
| `baseUrl` | `http://localhost:8080` | `http://httpbin:8080` |
| `pacing` | `1 second` | — |
| `scenarioName` | `HTTP showcase flow` | — |
