package org.galaxio.performance.demo.showcase.feeders

import io.gatling.core.feeder.{Feeder, Record}
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.feeders.faker.Predef._
import org.galaxio.gatling.feeders.faker._
import org.galaxio.gatling.feeders.{EnvFeeder, HttpJsonFeeder, VaultFeeder}

object CheckoutFeeders {

  // Picatinny's external sources return one record each and are read once, while the simulation is assembled:
  // an unreachable source stops the run before the first virtual user starts.
  private val fromHttp: Record[Any] =
    HttpJsonFeeder(s"$baseUrl/uuid", List("uuid")).iterator.rename("uuid", "runId").next()

  // DEMO_REGION=eu becomes region=eu. EnvFeeder skips a variable that is not set, so `withDefaults` below supplies it.
  private val fromEnvironment: Feeder[Any] =
    EnvFeeder(List("DEMO_REGION"), prefix = "DEMO_").iterator.rename("REGION", "region")

  // VaultFeeder logs in through AppRole and reads one secret. The stand answers both requests with a stub.
  private def fromVault: Record[String] =
    VaultFeeder(
      vaultUrl = getStringParam("vaultUrl"),
      secretPath = "secret/partner",
      roleId = getStringParam("vaultRoleId"),
      secretId = getStringParam("vaultSecretId"),
      keys = List("partnerKey"),
    ).head

  private val runContext: Map[String, Any] =
    Map[String, Any]("region" -> "local", "partnerKey" -> "partner-key-from-defaults") ++
      fromEnvironment.nextOption().getOrElse(Map.empty) ++
      fromHttp ++
      (if (getBooleanParam("picatinnyStand")) fromVault else Map.empty)

  // One feeder joins the shared order fields, new Faker fields, and the run context above into one customer record.
  def customers: Feeder[Any] =
    OrderFeeder.orders
      .withGenerated(
        "fullName"    -> Faker.person.fullName(),
        "email"       -> Faker.internet.email(),
        "phone"       -> Faker.phone.mobile(Country.US),
        "amount"      -> Faker.finance.amount(BigDecimal(10), BigDecimal(500)),
        "loginCookie" -> Faker.uuid.string.map(id => s"cart=$id; Path=/; HttpOnly"),
      )
      .withDefaults(runContext.toSeq: _*)
}
