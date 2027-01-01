# Reference: Configuration

Three files under `src/test/resources/` configure simulations, Gatling writers, and logging.

## `simulation.conf`

Every key is read by `SimulationConfig` in `showcase.scala`, `schema-registry-sbt2/build.sbt` (`schemaRegistryUrl`), or Picatinny itself (`picatinny.*`).

Source: [src/test/resources/simulation.conf](../../src/test/resources/simulation.conf)

```hocon
# Comma-separated protocol selector: http (default), jdbc, kafka, kafka-avro, amqp, all.
protocols = "http"

baseUrl = "http://localhost:8080"
intensity = "60 rpm"
stagesNumber = 3
rampDuration = 15 seconds
stageDuration = 30 seconds
testDuration = 3 minutes
pacing = 1 second
scenarioName = "HTTP showcase flow"

dbUrl = "jdbc:postgresql://localhost:5432/postgres"
dbUser = "postgres"
dbPassword = "postgres"

# schemaRegistryUrl is read by both schema-registry-sbt2/build.sbt (register/download tasks) and KafkaAvroActions.
kafkaUrl = "localhost:9092"
kafkaTopic = "myTopic"
schemaRegistryUrl = "http://localhost:8081"
orderSchema = "target/schemas/myTopic.avro-value-1.avsc"

amqpHost = "localhost"
amqpPort = 5672
amqpLogin = "guest"
amqpPassword = "guest"
amqpQueue = "my_queue"

# MixedLoad: new customers per unit of time, next to the visitors set by `intensity`.
checkoutIntensity = "20 rpm"
# Where MixedLoad keeps customer sessions between runs: file, redis, postgres.
sessionStore = "file"
# true needs the `picatinny` Compose profile: Redis keeps the stock, WireMock stands in for Vault and the invoice service.
picatinnyStand = false
redisHost = "localhost"
redisPort = 6379
invoiceUrl = "https://localhost:8443"
vaultUrl = "http://localhost:8200"
vaultRoleId = "demo-role"
# Picatinny masks the values of keys named like a secret, so these two are logged as ******.
vaultSecretId = "demo-secret-id"
jwtSecret = "demo-jwt-secret-of-the-local-stand"

# Enables Picatinny's startup ASCII load-profile banner without verbose diagnostics dumps.
picatinny.startup.banner.enabled = true
picatinny.diagnostics.enabled = false
```

## `gatling.conf`

Configures report response-time indicators and limits writers to `console` and `file`. The removed OSS `graphite` writer is not present.

Source: [src/test/resources/gatling.conf](../../src/test/resources/gatling.conf)

```hocon
gatling {
  charting {
    indicators {
      lowerBound  = 200
      higherBound = 1000
      percentile1 = 50
      percentile2 = 75
      percentile3 = 95
      percentile4 = 99
    }
  }
  data {
    # Only console and file writers are enabled: Gatling 3.12+ removed the legacy OSS metrics writer.
    # simulation.log produced by `file` feeds both the HTML report and `galaxio report gatling`.
    writers = [console, file]
  }
}
```

## `logback.xml`

Keeps the root level at `ERROR` while routing `org.galaxio.gatling.diagnostics` at `INFO` to the `BANNER` console appender (`additivity="false"`), so `Stability` and `MaxPerformance` always print Picatinny's load banner without extra environment variables.
