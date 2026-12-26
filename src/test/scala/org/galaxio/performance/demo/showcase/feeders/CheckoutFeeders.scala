package org.galaxio.performance.demo.showcase.feeders

import io.gatling.core.feeder.{Feeder, Record}
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.feeders.faker.Predef._
import org.galaxio.gatling.feeders.faker._
import org.galaxio.gatling.feeders.{EnvFeeder, HttpJsonFeeder, VaultFeeder}
import org.galaxio.performance.demo.showcase.picatinnyStand

/** Data of the customers of `MixedLoad`: generated fields, different for everyone, and values read from outside, the same for
  * the whole run.
  *
  * Picatinny's `HttpJsonFeeder`, `EnvFeeder` and `VaultFeeder` each return a feeder of one record. They are read here once,
  * while the simulation is assembled, so a source that does not answer stops the run before the first virtual user starts.
  */
object CheckoutFeeders {

  /** `HttpJsonFeeder` takes the listed top-level fields of a JSON answer; `rename` gives the field the name the scenario uses,
    * and `requireKeys` stops the run when the answer has no such field.
    *
    * {{{
    * GET /uuid  ->  {"uuid": "1c9f3c04-0c06-43f6-a4d0-b099b65d58df"}
    * result     ->  Map(runId -> 1c9f3c04-0c06-43f6-a4d0-b099b65d58df)
    * }}}
    */
  private val runId: Record[Any] =
    HttpJsonFeeder(s"$baseUrl/uuid", List("uuid")).iterator.requireKeys("uuid").rename("uuid", "runId").next()

  /** `EnvFeeder` reads environment variables and cuts the prefix off their names. It returns no record when none is set.
    *
    * {{{
    * DEMO_REGION=eu  ->  Map(region -> eu)
    * not set         ->  Map(region -> local)
    * }}}
    */
  private val region: Record[Any] =
    EnvFeeder(List("DEMO_REGION"), prefix = "DEMO_").iterator
      .rename("REGION", "region")
      .nextOption()
      .getOrElse(Map("region" -> "local"))

  /** `VaultFeeder` logs in to Vault through AppRole and reads the listed keys of one secret. A missing key is only a warning in
    * its log, so `requireKeys` turns it into an error.
    *
    * {{{
    * -DpicatinnyStand=true  ->  Map(partnerKey -> partner-key-from-vault)
    * default                ->  Map(partnerKey -> partner-key-from-defaults)
    * }}}
    */
  private val partnerKey: Record[Any] =
    if (picatinnyStand)
      VaultFeeder(
        vaultUrl = getStringParam("vaultUrl"),
        secretPath = "secret/partner",
        roleId = getStringParam("vaultRoleId"),
        secretId = getStringParam("vaultSecretId"),
        keys = List("partnerKey"),
      ).iterator.requireKeys("partnerKey").next()
    else Map("partnerKey" -> "partner-key-from-defaults")

  /** One record per virtual user. `withGenerated` adds Faker fields to the records of another feeder, `withDefaults` adds fixed
    * values to those that lack them.
    *
    * {{{
    * orderId     -> 00ef190c-f1e3-45c2-b668-5256560b380c           // from OrderFeeder
    * customerId  -> customer-584a93be-5bcb-442a-8b1b-1ee3cd611355  // from OrderFeeder
    * sku         -> sku-Ocfgh7gvk1                                 // from OrderFeeder
    * quantity    -> 3                                              // from OrderFeeder
    * fullName    -> Robert Smirnov
    * email       -> gabriel.garcia.4Y83hr@example.com
    * phone       -> +16465012368
    * amount      -> 95.80
    * loginCookie -> cart=14872529-1d3b-403a-8a14-4f83a2640504; Path=/; HttpOnly
    * runId       -> 1c9f3c04-0c06-43f6-a4d0-b099b65d58df           // the same for the whole run
    * region      -> eu                                             // the same for the whole run
    * partnerKey  -> partner-key-from-vault                         // the same for the whole run
    * }}}
    */
  val customers: Feeder[Any] =
    OrderFeeder.orders
      .withGenerated(
        "fullName"    -> Faker.person.fullName(),
        "email"       -> Faker.internet.email(),
        "phone"       -> Faker.phone.mobile(Country.US),
        "amount"      -> Faker.finance.amount(BigDecimal(10), BigDecimal(500)),
        "loginCookie" -> Faker.uuid.string.map(id => s"cart=$id; Path=/; HttpOnly"),
      )
      .withDefaults((runId ++ region ++ partnerKey).toSeq: _*)
}
