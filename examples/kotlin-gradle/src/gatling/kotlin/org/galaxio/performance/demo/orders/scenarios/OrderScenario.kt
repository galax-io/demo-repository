package org.galaxio.performance.demo.orders.scenarios

import io.gatling.javaapi.core.CoreDsl.scenario
import io.gatling.javaapi.core.ScenarioBuilder
import org.galaxio.performance.demo.orders.cases.AmqpActions
import org.galaxio.performance.demo.orders.cases.HttpActions
import org.galaxio.performance.demo.orders.cases.JdbcActions
import org.galaxio.performance.demo.orders.cases.KafkaActions
import org.galaxio.performance.demo.orders.feeders.OrderFeeder

object OrderScenario {

    /** Runs once, before the customers. */
    val prepareDatabase: ScenarioBuilder = scenario("Prepare the database")
        .exec(JdbcActions.createTable)

    /** One customer places an order over HTTP, and the same order goes through PostgreSQL, Kafka and RabbitMQ. */
    val order: ScenarioBuilder = scenario("Order")
        .feed(OrderFeeder.orders)
        .exec(HttpActions.signIn)
        .exec(HttpActions.placeOrder)
        .exec(JdbcActions.insertOrder)
        .exec(JdbcActions.selectOrder)
        .exec(KafkaActions.orderRoundTrip)
        .exec(AmqpActions.orderRoundTrip)
}
