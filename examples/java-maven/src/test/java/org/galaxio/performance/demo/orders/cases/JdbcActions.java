package org.galaxio.performance.demo.orders.cases;

import io.gatling.javaapi.core.ChainBuilder;
import org.galaxio.gatling.javaapi.JdbcDsl;
import org.galaxio.gatling.javaapi.check.simpleCheckType;

import java.util.Map;

import static io.gatling.javaapi.core.CoreDsl.exec;

@SuppressWarnings({"deprecation", "removal"})
public final class JdbcActions {

    /**
     * {@code IF NOT EXISTS} lets every run start on the same stand without a script that prepares the database.
     */
    public static final ChainBuilder createTable = exec(
            JdbcDsl.jdbc("JDBC CREATE TABLE").rawSql("""
                    CREATE TABLE IF NOT EXISTS demo_orders (
                      order_id TEXT PRIMARY KEY,
                      sku      TEXT NOT NULL,
                      quantity INTEGER NOT NULL
                    )"""));

    public static final ChainBuilder insertOrder = exec(
            JdbcDsl.jdbc("JDBC INSERT order")
                    .insertInto("demo_orders", "order_id", "sku", "quantity")
                    .values(Map.of(
                            "order_id", "#{orderId}",
                            "sku", "#{sku}",
                            "quantity", "#{quantity}")));

    /**
     * Reads the order back. {@code NonEmpty} fails the request when the database has no such row, so a lost or changed
     * order is an error in the report.
     */
    public static final ChainBuilder selectOrder = exec(
            JdbcDsl.jdbc("JDBC SELECT order")
                    .queryP("""
                            SELECT order_id FROM demo_orders
                            WHERE order_id = {orderId} AND sku = {sku} AND quantity = {quantity}""")
                    .params(Map.of(
                            "orderId", "#{orderId}",
                            "sku", "#{sku}",
                            "quantity", "#{quantity}"))
                    .check(JdbcDsl.simpleCheck(simpleCheckType.NonEmpty)));

    private JdbcActions() {
    }
}
