# Reference: Picatinny Integration

The demo uses `gatling-picatinny` `1.32.1`. `MixedLoad` runs the features below together; `Debug`, `Stability`, and `MaxPerformance` use the first four groups.

## Feature Groups

| Group | API | Files | Compose profile |
| --- | --- | --- | --- |
| Configuration | `SimulationConfig`, `IntensityConverter` | [`showcase.scala`](../../src/test/scala/org/galaxio/performance/demo/showcase/showcase.scala), [`MixedLoad.scala`](../../src/test/scala/org/galaxio/performance/demo/showcase/MixedLoad.scala), [`simulation.conf`](../../src/test/resources/simulation.conf) | — |
| Banner and diagnostics | `Utility.banner`, `Utility.diagnostics` | [`MixedLoad.scala`](../../src/test/scala/org/galaxio/performance/demo/showcase/MixedLoad.scala), [`Debug.scala`](../../src/test/scala/org/galaxio/performance/demo/showcase/Debug.scala), [`logback.xml`](../../src/test/resources/logback.xml) | — |
| Secret masking | built into `SimulationConfig` | `jwtSecret` and `vaultSecretId` in [`simulation.conf`](../../src/test/resources/simulation.conf) | — |
| Generated data | `GeneratedFeeder`, `Faker`, `withGenerated`, `rename`, `withDefaults` | [`OrderFeeder.scala`](../../src/test/scala/org/galaxio/performance/demo/showcase/feeders/OrderFeeder.scala), [`CheckoutFeeders.scala`](../../src/test/scala/org/galaxio/performance/demo/showcase/feeders/CheckoutFeeders.scala) | — |
| External data | `HttpJsonFeeder`, `EnvFeeder`, `VaultFeeder` | [`CheckoutFeeders.scala`](../../src/test/scala/org/galaxio/performance/demo/showcase/feeders/CheckoutFeeders.scala) | `picatinny` for `VaultFeeder` |
| Request bodies | `jsonBody`, `xmlBody`, `postTemplate` | [`CheckoutActions.scala`](../../src/test/scala/org/galaxio/performance/demo/showcase/cases/CheckoutActions.scala), [`shipment.json`](../../src/test/resources/templates/shipment.json) | `picatinny` for `xmlBody` |
| JWT | `jwt`, `ClaimsBuilder`, `setJwtAsBearer` | [`CheckoutActions.scala`](../../src/test/scala/org/galaxio/performance/demo/showcase/cases/CheckoutActions.scala) | — |
| Load profile | `ProfileBuilderNew` | [`MixedLoad.scala`](../../src/test/scala/org/galaxio/performance/demo/showcase/MixedLoad.scala), [`storefront.yaml`](../../src/test/resources/profiles/storefront.yaml) | — |
| Transactions | `SimulationWithTransactions`, `startTransaction`, `endTransaction` | [`CheckoutScenario.scala`](../../src/test/scala/org/galaxio/performance/demo/showcase/scenarios/CheckoutScenario.scala) | — |
| Redis commands | `SETNX`, `DECRBY` | [`StockActions.scala`](../../src/test/scala/org/galaxio/performance/demo/showcase/cases/StockActions.scala) | `picatinny` |
| Session storage | `SessionStorage`, `restoreCookies`, `JsonFileBackend`, `RedisBackend`, `JdbcStorageBackend` | [`CustomerSessions.scala`](../../src/test/scala/org/galaxio/performance/demo/showcase/storage/CustomerSessions.scala), [`CheckoutScenario.scala`](../../src/test/scala/org/galaxio/performance/demo/showcase/scenarios/CheckoutScenario.scala) | `picatinny` for Redis, `jdbc` for PostgreSQL |

OpenNFR assertions are shown in the tutorial [Set Requirements and Get a Verdict](../tutorials/requirements.md). Not used in the demo: the deprecated `Random*Feeder`, `assertionFromYaml`, and `ProfileBuilder`. `SessionStorage`, `postTemplate`, `EnvFeeder`, and `HttpJsonFeeder` have no Java or Kotlin API.

## `MixedLoad`

Three populations start at the same time. Without `-DpicatinnyStand=true` the simulation needs only `httpbin`.

| Scenario | Users per second | Requests |
| --- | --- | --- |
| `browsing` | `intensity` | One request per user, chosen by the shares in `profiles/storefront.yaml`: 60% home, 30% search, 10% add to cart |
| `New customer` | `checkoutIntensity` | `GET /bearer`, `GET /cookies`, then the transaction `Checkout`: stock in Redis (with `picatinnyStand`), order, pause, XML invoice (with `picatinnyStand`), shipment |
| `Returning customer` | `checkoutIntensity` | `GET /bearer with a saved token`: the token a previous run saved; absent when nothing is saved |

The report shows the transaction `Checkout` as a request of its own. Its time includes the pause, and it fails when a request inside it fails. A customer who fails before the checkout does not start it, and only customers without a failed request are saved for the next run. Picatinny `1.32.1` pairs the end of a transaction with the latest start of any user, so when several users are in `Checkout` at once, its response times are wrong; its count and its failures are not affected.

### Parameters

| Parameter | Default | Meaning |
| --- | --- | --- |
| `checkoutIntensity` | `20 rpm` | New customers, in `rps`, `rpm`, or `rph` |
| `sessionStore` | `file` | `file` is `target/checkout-sessions.json`; `redis` is the key `gatling:auth:storage`; `postgres` is the table `gatling_session_storage` |
| `picatinnyStand` | `false` | `true` reads the partner key with `VaultFeeder`, counts the stock in Redis, and requests the XML invoice |

Each run replaces the saved sessions. The saved token expires after 5 minutes; `httpbin` does not check it.

### WireMock Stubs

The `wiremock` service stands in for two external systems. Its answers are in `stand/wiremock/mappings/`; any other request gets `404`.

| System | Request | Answer |
| --- | --- | --- |
| Vault | `POST /v1/auth/approle/login` for the role `demo-role` | `{"auth": {"client_token": "demo-vault-token"}}` |
| Vault | `GET /v1/secret/partner` with that token | `{"data": {"partnerKey": "partner-key-from-vault"}}` |
| Invoice service | `POST /invoices` with `Content-Type: application/xml` and an `invoice` with `orderId` and `amount` | `<invoice>` with the same `orderId` and `amount`, and `<status>issued</status>` |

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
