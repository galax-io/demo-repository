package org.galaxio.performance.demo.showcase

import com.redis.RedisClientPool
import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.profile.ProfileBuilderNew
import org.galaxio.gatling.storage._
import org.galaxio.gatling.transactions.Predef._
import org.galaxio.gatling.utils.IntensityConverter.getIntensityFromString
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.demo.showcase.cases.StockActions
import org.galaxio.performance.demo.showcase.scenarios.CheckoutScenario

// Visitors who browse, new customers who buy, and customers who come back, all at the same time. By default only
// httpbin is needed; -DpicatinnyStand=true adds Redis and the Vault stub of the `picatinny` Compose profile.
// startTransaction and endTransaction work only in a SimulationWithTransactions.
class MixedLoad extends SimulationWithTransactions {

  private def injector(usersPerSecond: Double) = Seq(
    rampUsersPerSec(0) to usersPerSecond during rampDuration,
    constantUsersPerSec(usersPerSecond) during stageDuration,
  )

  // The YAML profile holds the requests and their intensities; toRandomScenario turns the intensities into shares.
  // How many visitors come is still decided by `intensity`.
  private val browsing =
    ProfileBuilderNew
      .buildFromYaml("src/test/resources/profiles/storefront.yaml")
      .selectProfile("browsing")
      .toRandomScenario

  private val redis = Option.when(getBooleanParam("picatinnyStand"))(new RedisClientPool(redisHost, redisPort))

  private val reserveStock = redis.fold(exec(session => session))(StockActions.reserveStock)

  private val sessionBackend = getStringParam("sessionStore") match {
    case "file"     => JsonFileBackend("target/checkout-sessions.json")
    case "redis"    => RedisBackend(redisHost, redisPort)
    case "postgres" => JdbcStorageBackend(dbUrl, username = dbUser, password = dbPassword)
    case other      =>
      throw new IllegalArgumentException(s"Unknown sessionStore '$other'. Allowed values: file, redis, postgres")
  }

  // The customers of this run are kept apart from those a previous run saved: a storage without records cannot feed
  // a scenario, so returning customers appear from the second run on.
  private val savedSessions    = SessionStorage(sessionBackend).load()
  private val sessions         = SessionStorage(sessionBackend)
  private val checkoutInjector = injector(getIntensityFromString(getStringParam("checkoutIntensity")))
  private val returning        =
    Option.when(savedSessions.size > 0)(CheckoutScenario.returningCustomer(savedSessions).inject(checkoutInjector))

  Utility.banner(injector(intensity))

  // JdbcStorageBackend appends, so the records of the previous run are dropped first.
  override def after(): Unit = {
    if (sessions.size > 0) {
      sessionBackend.clear()
      sessionBackend.save(sessions.toFeeder)
    }
    redis.foreach(_.close())
  }

  // The HTTP protocol is set here, on the whole setUp: that is where Picatinny adds its transactions protocol.
  setUp(
    List(
      browsing.inject(injector(intensity)),
      CheckoutScenario.newCustomer(sessions, reserveStock).inject(checkoutInjector),
    ) ++ returning,
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
}
