@file:Suppress("DEPRECATION")

package org.galaxio.performance.demo.orders.cases

import io.gatling.javaapi.core.ChainBuilder
import io.gatling.javaapi.core.CoreDsl.exec
import org.galaxio.gatling.javaapi.JdbcDsl.jdbc
import org.galaxio.gatling.javaapi.JdbcDsl.simpleCheck
import org.galaxio.gatling.javaapi.check.simpleCheckType

object JdbcActions {

    /** `IF NOT EXISTS` lets every run start on the same stand without a script that prepares the database. */
    val createTable: ChainBuilder = exec(
        jdbc("JDBC CREATE TABLE").rawSql(
            """
            CREATE TABLE IF NOT EXISTS demo_orders (
              order_id TEXT PRIMARY KEY,
              sku      TEXT NOT NULL,
              quantity INTEGER NOT NULL
            )
            """.trimIndent(),
        ),
    )

    val insertOrder: ChainBuilder = exec(
        jdbc("JDBC INSERT order")
            .insertInto("demo_orders", "order_id", "sku", "quantity")
            .values(
                mapOf<String, Any>(
                    "order_id" to "#{orderId}",
                    "sku" to "#{sku}",
                    "quantity" to "#{quantity}",
                ),
            ),
    )

    /**
     * Reads the order back. `NonEmpty` fails the request when the database has no such row, so a lost or changed order is
     * an error in the report.
     */
    val selectOrder: ChainBuilder = exec(
        jdbc("JDBC SELECT order")
            .queryP(
                """
                SELECT order_id FROM demo_orders
                WHERE order_id = {orderId} AND sku = {sku} AND quantity = {quantity}
                """.trimIndent(),
            )
            .params(
                mapOf<String, Any>(
                    "orderId" to "#{orderId}",
                    "sku" to "#{sku}",
                    "quantity" to "#{quantity}",
                ),
            )
            .check(simpleCheck(simpleCheckType.NonEmpty)),
    )
}
