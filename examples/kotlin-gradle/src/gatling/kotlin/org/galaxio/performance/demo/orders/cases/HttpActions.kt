package org.galaxio.performance.demo.orders.cases

import io.gatling.javaapi.core.ChainBuilder
import io.gatling.javaapi.core.CoreDsl.StringBody
import io.gatling.javaapi.core.CoreDsl.exec
import io.gatling.javaapi.core.CoreDsl.jsonPath
import io.gatling.javaapi.http.HttpDsl.http
import io.gatling.javaapi.http.HttpDsl.status
import org.galaxio.gatling.javaapi.SimulationConfig.getStringParam
import org.galaxio.gatling.javaapi.utils.Jwt.claims
import org.galaxio.gatling.javaapi.utils.Jwt.jwt
import org.galaxio.gatling.javaapi.utils.Jwt.setJwtAsBearer
import java.time.Duration

object HttpActions {

    /**
     * The subject comes from the session, so every virtual user signs a token of its own.
     *
     * ```
     * {"iss": "demo-repository", "sub": "gabriel.garcia.4Y83hr@example.com", "iat": 1798329600, "exp": 1798329900}
     * ```
     */
    private val customerToken = jwt("HS256", getStringParam("jwtSecret"))
        .defaultHeader()
        .claims(
            claims()
                .issuer("demo-repository")
                .subject("#{email}")
                .expiresIn(Duration.ofMinutes(5))
                .issuedAtNow(),
        )

    /** `setJwtAsBearer` signs the token and keeps it in the session: `Authorization = Bearer eyJhbGciOi...`. */
    val signIn: ChainBuilder = exec(setJwtAsBearer(customerToken))
        .exec(
            http("GET /bearer")
                .get("/bearer")
                .header("Authorization", "#{Authorization}")
                .check(status().shouldBe(200))
                .check(jsonPath("$.authenticated").shouldBe("true"))
                .check(jsonPath("$.token").transform { token -> "Bearer $token" }.isEL("#{Authorization}")),
        )

    val placeOrder: ChainBuilder = exec(
        http("POST /anything/orders")
            .post("/anything/orders")
            .header("Authorization", "#{Authorization}")
            .body(StringBody(OrderPayload.order))
            .check(status().shouldBe(200))
            .check(jsonPath("$.json.orderId").isEL("#{orderId}"))
            .check(jsonPath("$.json.sku").isEL("#{sku}"))
            .check(jsonPath("$.json.quantity").isEL("#{quantity}"))
            .check(jsonPath("$.json.customer.name").isEL("#{fullName}"))
            .check(jsonPath("$.json.customer.email").isEL("#{email}"))
            .check(jsonPath("$.json.customer.phone").isEL("#{phone}")),
    )
}
