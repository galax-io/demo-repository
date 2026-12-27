package org.galaxio.performance.demo.orders.cases

import org.galaxio.gatling.javaapi.TemplateSyntax.fieldArr
import org.galaxio.gatling.javaapi.TemplateSyntax.fieldObj
import org.galaxio.gatling.javaapi.TemplateSyntax.makeJson
import org.galaxio.gatling.javaapi.TemplateSyntax.sessionVar

object OrderPayload {

    /**
     * Picatinny's body DSL. `sessionVar` takes a value from the session of the virtual user, so one template serves the
     * HTTP request and both messages.
     *
     * ```
     * {
     *   "orderId": "00ef190c-f1e3-45c2-b668-5256560b380c",
     *   "sku": "SKU-OizC0tivjL",
     *   "quantity": "3",
     *   "customer": {
     *     "name": "Robert Smirnov",
     *     "email": "gabriel.garcia.4Y83hr@example.com",
     *     "phone": "+16465012368"
     *   },
     *   "tags": ["demo", "kotlin"]
     * }
     * ```
     */
    val order: String = makeJson(
        sessionVar("orderId", "orderId"),
        sessionVar("sku", "sku"),
        sessionVar("quantity", "quantity"),
        fieldObj(
            "customer",
            sessionVar("name", "fullName"),
            sessionVar("email", "email"),
            sessionVar("phone", "phone"),
        ),
        fieldArr("tags", "demo", "kotlin"),
    )
}
