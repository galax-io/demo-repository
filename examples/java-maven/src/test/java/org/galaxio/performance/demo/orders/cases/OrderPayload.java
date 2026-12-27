package org.galaxio.performance.demo.orders.cases;

import static org.galaxio.gatling.javaapi.TemplateSyntax.fieldArr;
import static org.galaxio.gatling.javaapi.TemplateSyntax.fieldObj;
import static org.galaxio.gatling.javaapi.TemplateSyntax.makeJson;
import static org.galaxio.gatling.javaapi.TemplateSyntax.sessionVar;

public final class OrderPayload {

    /**
     * Picatinny's body DSL. {@code sessionVar} takes a value from the session of the virtual user, so one template
     * serves the HTTP request and both messages.
     *
     * <pre>{@code
     * {
     *   "orderId": "00ef190c-f1e3-45c2-b668-5256560b380c",
     *   "sku": "SKU-OizC0tivjL",
     *   "quantity": "3",
     *   "customer": {
     *     "name": "Robert Smirnov",
     *     "email": "gabriel.garcia.4Y83hr@example.com",
     *     "phone": "+16465012368"
     *   },
     *   "tags": ["demo", "java"]
     * }
     * }</pre>
     */
    public static final String ORDER = makeJson(
            sessionVar("orderId", "orderId"),
            sessionVar("sku", "sku"),
            sessionVar("quantity", "quantity"),
            fieldObj("customer",
                    sessionVar("name", "fullName"),
                    sessionVar("email", "email"),
                    sessionVar("phone", "phone")),
            fieldArr("tags", "demo", "java"));

    private OrderPayload() {
    }
}
