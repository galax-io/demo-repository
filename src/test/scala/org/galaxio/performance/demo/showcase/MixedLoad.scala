package org.galaxio.performance.demo.showcase

import com.redis.RedisClientPool
import io.gatling.core.Predef._
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.profile.ProfileBuilderNew
import org.galaxio.gatling.transactions.Predef._
import org.galaxio.gatling.utils.IntensityConverter.getIntensityFromString
import org.galaxio.gatling.utils.Utility
import org.galaxio.performance.demo.showcase.scenarios.CheckoutScenario
import org.galaxio.performance.demo.showcase.storage.CustomerSessions

/** Visitors who browse, new customers who buy, and customers who come back, all at the same time.
  *
  * By default only httpbin is needed; `-DpicatinnyStand=true` adds Redis and the Vault stub of the `picatinny` Compose profile.
  * `startTransaction` and `endTransaction` work only in a `SimulationWithTransactions`.
  */
class MixedLoad extends SimulationWithTransactions {

  private def injector(usersPerSecond: Double) = Seq(
    rampUsersPerSec(0) to usersPerSecond during rampDuration,
    constantUsersPerSec(usersPerSecond) during stageDuration,
  )

  /** The YAML profile holds the requests and their intensities, and `toRandomScenario` turns the intensities into shares. How
    * many visitors come is still decided by `intensity`.
    *
    * {{{
    * Storefront home         600 rph  ->  60% of visitors
    * Storefront search       300 rph  ->  30%
    * Storefront add to cart  100 rph  ->  10%
    * }}}
    */
  private val browsing =
    ProfileBuilderNew
      .buildFromYaml("src/test/resources/profiles/storefront.yaml")
      .selectProfile("browsing")
      .toRandomScenario

  private val redis            = new RedisClientPool(redisHost, redisPort)
  private val sessions         = CustomerSessions.fromConfig()
  private val checkoutInjector = injector(getIntensityFromString(getStringParam("checkoutIntensity")))

  private val newCustomers       = CheckoutScenario.newCustomer(sessions.current, redis).inject(checkoutInjector)
  private val returningCustomers = Option.when(sessions.previous.size > 0)(
    CheckoutScenario.returningCustomer(sessions.previous).inject(checkoutInjector),
  )

  Utility.banner(injector(intensity))

  override def after(): Unit = {
    sessions.replacePrevious()
    redis.close()
  }

  /** The HTTP protocol is set on the whole `setUp`, because that is where Picatinny adds its transactions protocol. */
  setUp(
    List(browsing.inject(injector(intensity)), newCustomers) ++ returningCustomers,
  ).protocols(httpProtocol)
    .maxDuration(testDuration)
}
