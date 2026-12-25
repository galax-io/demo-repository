# How-to: Read Simulation Results

Every run writes its output to a timestamped folder under `target/gatling/<simulation>-<timestamp>/` using Gatling's `console` and `file` writers.

## 1. Gatling HTML Report

Open `target/gatling/<run>/index.html` in a browser. The HTML report displays response time distributions, percentiles, throughput, active users, and assertion outcomes.

## 2. `galaxio report gatling`

`galaxio report gatling` decodes Gatling's binary `simulation.log` directly from `target/gatling/` without re-running Gatling:

```bash
galaxio report gatling
```

To write `<run>/js/stats.json` for automation or inspection with `jq`:

```bash
galaxio report gatling -o stats --overwrite
```

You can also target a specific run directory:

```bash
galaxio report gatling -o stats --overwrite target/gatling/<run>
```

## Percentile Differences with Gatling `3.13.5`

`galaxio report gatling` computes percentiles using the same algorithm as Gatling `3.11`–`3.12`. Because Gatling `3.13.5` updated its internal histogram bucketing, individual percentile numbers (`p50`, `p75`, `p95`, `p99`) printed by `galaxio report gatling` can differ slightly from `index.html` for the same run. Treat the HTML report and `galaxio report gatling` consistently rather than comparing mixed percentile series.

## No Pass/Fail Verdict from `galaxio report`

`galaxio report gatling` is a reporting tool: it decodes and summarizes `simulation.log` and does not emit a pass/fail verdict on request health or assertions. Whether a simulation passed is decided strictly by Gatling's assertions and the `sbt` exit code.

## Checking Request Names in `stats.json`

Expected request names written to `stats.json` across all protocols:

- HTTP: `GET /json`, `GET /get`, `GET /headers`, `POST /anything/orders/preview`, `GET /status/200`
- JDBC: `JDBC CREATE TABLE`, `JDBC INSERT order`, `JDBC SELECT order`
- Kafka: `Kafka order round trip`, `Kafka Avro order round trip`
- AMQP: `AMQP order round trip`
