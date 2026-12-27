package org.galaxio.performance.demo.orders.cases;

import io.gatling.javaapi.core.ChainBuilder;
import org.galaxio.gatling.utils.jwt.JwtGeneratorBuilder;

import java.time.Duration;

import static io.gatling.javaapi.core.CoreDsl.StringBody;
import static io.gatling.javaapi.core.CoreDsl.exec;
import static io.gatling.javaapi.core.CoreDsl.jsonPath;
import static io.gatling.javaapi.http.HttpDsl.http;
import static io.gatling.javaapi.http.HttpDsl.status;
import static org.galaxio.gatling.javaapi.SimulationConfig.getStringParam;
import static org.galaxio.gatling.javaapi.utils.Jwt.claims;
import static org.galaxio.gatling.javaapi.utils.Jwt.jwt;
import static org.galaxio.gatling.javaapi.utils.Jwt.setJwtAsBearer;

public final class HttpActions {

    /**
     * The subject comes from the session, so every virtual user signs a token of its own.
     *
     * <pre>{@code
     * {"iss": "demo-repository", "sub": "gabriel.garcia.4Y83hr@example.com", "iat": 1798329600, "exp": 1798329900}
     * }</pre>
     */
    private static final JwtGeneratorBuilder customerToken = jwt("HS256", getStringParam("jwtSecret"))
            .defaultHeader()
            .claims(claims()
                    .issuer("demo-repository")
                    .subject("#{email}")
                    .expiresIn(Duration.ofMinutes(5))
                    .issuedAtNow());

    /**
     * {@code setJwtAsBearer} signs the token and keeps it in the session: {@code Authorization = Bearer eyJhbGciOi...}.
     */
    public static final ChainBuilder signIn = exec(setJwtAsBearer(customerToken))
            .exec(http("GET /bearer")
                    .get("/bearer")
                    .header("Authorization", "#{Authorization}")
                    .check(status().is(200))
                    .check(jsonPath("$.authenticated").is("true"))
                    .check(jsonPath("$.token").transform(token -> "Bearer " + token).isEL("#{Authorization}")));

    public static final ChainBuilder placeOrder = exec(
            http("POST /anything/orders")
                    .post("/anything/orders")
                    .header("Authorization", "#{Authorization}")
                    .body(StringBody(OrderPayload.ORDER))
                    .check(status().is(200))
                    .check(jsonPath("$.json.orderId").isEL("#{orderId}"))
                    .check(jsonPath("$.json.sku").isEL("#{sku}"))
                    .check(jsonPath("$.json.quantity").isEL("#{quantity}"))
                    .check(jsonPath("$.json.customer.name").isEL("#{fullName}"))
                    .check(jsonPath("$.json.customer.email").isEL("#{email}"))
                    .check(jsonPath("$.json.customer.phone").isEL("#{phone}")));

    private HttpActions() {
    }
}
