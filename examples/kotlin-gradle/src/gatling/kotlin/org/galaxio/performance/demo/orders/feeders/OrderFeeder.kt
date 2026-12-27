package org.galaxio.performance.demo.orders.feeders

import org.galaxio.gatling.javaapi.FakerApi.countryUS
import org.galaxio.gatling.javaapi.FakerApi.email
import org.galaxio.gatling.javaapi.FakerApi.field
import org.galaxio.gatling.javaapi.FakerApi.fullName
import org.galaxio.gatling.javaapi.FakerApi.intBetween
import org.galaxio.gatling.javaapi.FakerApi.phoneMobile
import org.galaxio.gatling.javaapi.FakerApi.sku
import org.galaxio.gatling.javaapi.FakerApi.uuidString
import org.galaxio.gatling.javaapi.Feeders.GeneratedFeeder

object OrderFeeder {

    /**
     * Picatinny's `GeneratedFeeder` makes an endless feeder from named generators: every virtual user gets a new record,
     * and the feeder never runs out.
     *
     * ```
     * orderId  -> 00ef190c-f1e3-45c2-b668-5256560b380c
     * sku      -> SKU-OizC0tivjL
     * quantity -> 3
     * fullName -> Robert Smirnov
     * email    -> gabriel.garcia.4Y83hr@example.com
     * phone    -> +16465012368
     * ```
     */
    val orders: Iterator<Map<String, Any>> = GeneratedFeeder(
        field("orderId", uuidString()),
        field("sku", sku()),
        field("quantity", intBetween(1, 3)),
        field("fullName", fullName()),
        field("email", email()),
        field("phone", phoneMobile(countryUS())),
    )
}
