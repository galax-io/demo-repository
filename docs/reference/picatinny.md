# Reference: Picatinny Integration

`gatling-picatinny` `1.31.0` supplies configuration loading, synthetic data generation, and the startup load banner.

## `SimulationConfig`

`showcase.scala` reads shared and protocol parameters through `org.galaxio.gatling.config.SimulationConfig._` (`getStringParam`, `getIntParam`, `getDurationParam`), while `Stability` and `MaxPerformance` read `intensity`, `stagesNumber`, `rampDuration`, `stageDuration`, and `testDuration`.

Source: [src/test/scala/org/galaxio/performance/demo/showcase/Stability.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/Stability.scala)

```scala
  val injector = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )

  private val selected = selectedProtocols

  // Prints Picatinny's ASCII load profile to the console via the BANNER logger in logback.xml.
  org.galaxio.gatling.utils.Utility.banner(injector)

  setUp(
    selected.map(_.loadPopulation(injector)): _*,
  ).maxDuration(testDuration)
```

## `Utility.banner` and `Utility.diagnostics`

- `Debug` calls `Utility.diagnostics()`.
- `Stability` and `MaxPerformance` call `Utility.banner(injector)` to print the `Picatinny Gatling Run` box with the `Workload` profile.
- `simulation.conf` sets `picatinny.startup.banner.enabled = true` and `picatinny.diagnostics.enabled = false`.
- `src/test/resources/logback.xml` binds logger `org.galaxio.gatling.diagnostics` at `INFO` with `additivity="false"` to the `BANNER` appender so the banner renders without setting `ROOT_LOGGING_LEVEL`.

## `GeneratedFeeder` and `Faker`

`OrderFeeder` uses `GeneratedFeeder` and `Faker` instead of deprecated `Random*Feeder` helpers. See [Feeders](feeders.md).
