package org.galaxio.performance.demo.orders.feeders;

import java.util.Iterator;
import java.util.Map;

import static org.galaxio.gatling.javaapi.FakerApi.countryUS;
import static org.galaxio.gatling.javaapi.FakerApi.email;
import static org.galaxio.gatling.javaapi.FakerApi.field;
import static org.galaxio.gatling.javaapi.FakerApi.fullName;
import static org.galaxio.gatling.javaapi.FakerApi.intBetween;
import static org.galaxio.gatling.javaapi.FakerApi.phoneMobile;
import static org.galaxio.gatling.javaapi.FakerApi.sku;
import static org.galaxio.gatling.javaapi.FakerApi.uuidString;
import static org.galaxio.gatling.javaapi.Feeders.GeneratedFeeder;

public final class OrderFeeder {

    /**
     * Picatinny's {@code GeneratedFeeder} makes an endless feeder from named generators: every virtual user gets a new
     * record, and the feeder never runs out.
     *
     * <pre>{@code
     * orderId  -> 00ef190c-f1e3-45c2-b668-5256560b380c
     * sku      -> SKU-OizC0tivjL
     * quantity -> 3
     * fullName -> Robert Smirnov
     * email    -> gabriel.garcia.4Y83hr@example.com
     * phone    -> +16465012368
     * }</pre>
     */
    public static final Iterator<Map<String, Object>> orders = GeneratedFeeder(
            field("orderId", uuidString()),
            field("sku", sku()),
            field("quantity", intBetween(1, 3)),
            field("fullName", fullName()),
            field("email", email()),
            field("phone", phoneMobile(countryUS())));

    private OrderFeeder() {
    }
}
