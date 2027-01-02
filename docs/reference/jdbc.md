# Reference: JDBC Protocol

The `jdbc` protocol uses `gatling-jdbc-plugin` `1.9.0` and PostgreSQL driver `42.7.13` against `postgres:17.12` (Compose profile `jdbc` or `all`).

## Protocol Definition

Source: [src/test/scala/org/galaxio/performance/demo/showcase/showcase.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/showcase.scala)

```scala
  lazy val jdbcProtocol: Protocol = DB
    .url(dbUrl)
    .username(dbUser)
    .password(dbPassword)
    .connectionTimeout(10.seconds)
    .protocolBuilder
```

## Table Setup and Delivery Check

A one-off setup user runs `JDBC CREATE TABLE` via `andThen` before the load population starts, ensuring the table exists even when `-DdbUrl` points to a different database. Each user then inserts a unique `demo_orders` row and reads it back with `queryP`:

Source: [src/test/scala/org/galaxio/performance/demo/showcase/cases/JdbcActions.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/cases/JdbcActions.scala)

```scala
  val insertOrder: ChainBuilder = exec(
    jdbc("JDBC INSERT order")
      .insertInto("demo_orders", Columns("order_id", "sku", "quantity"))
      .values(
        "order_id" -> "#{orderId}",
        "sku"      -> "#{sku}",
        "quantity" -> "#{quantity}",
      ),
  )

  // Reads the inserted row back with a parameterized query and checks `sku:quantity` inside `.check(...)`.
  // Using a Gatling check (rather than session.markAsFailed in an exec block) ensures a missing row or
  // mismatched value records a failed JDBC request (KO) that trips Debug's assertions.
  val selectOrder: ChainBuilder = exec(
    jdbc("JDBC SELECT order")
      .queryP("SELECT sku, quantity FROM demo_orders WHERE order_id = {orderId}")
      .params("orderId" -> "#{orderId}")
      .check(
        allResults
          .transform(_.headOption.map(row => s"${row("sku")}:${row("quantity")}").getOrElse(""))
          .is("#{sku}:#{quantity}"),
      ),
  )
```

## Table Schema (`demo_orders`)

| Column | Type | Constraint |
| --- | --- | --- |
| `order_id` | `TEXT` | `PRIMARY KEY` |
| `sku` | `TEXT` | `NOT NULL` |
| `quantity` | `INTEGER` | `NOT NULL` |

## Parameters

| Property | Default | Compose network |
| --- | --- | --- |
| `dbUrl` | `jdbc:postgresql://localhost:5432/postgres` | `jdbc:postgresql://postgres:5432/postgres` |
| `dbUser` | `postgres` | — |
| `dbPassword` | `postgres` | — |
