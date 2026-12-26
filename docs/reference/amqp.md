# Reference: AMQP Protocol

The `amqp` protocol uses `gatling-amqp-plugin` `1.4.0` against RabbitMQ `4.1.8-management` (Compose profile `amqp` or `all`). Until `1.4.1`, `project/Dependencies.scala` excludes `io.netty` from the plugin, so the simulations run on the Netty of Gatling.

## Protocol Definition

The queue is explicitly declared with `durable = true`, `exclusive = false`, and `autoDelete = false` so it survives across simulation runs.

Source: [src/test/scala/org/galaxio/performance/demo/showcase/showcase.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/showcase.scala)

```scala
  lazy val amqpProtocol: Protocol = amqp
    .connectionFactory(
      rabbitmq
        .host(amqpHost)
        .port(amqpPort)
        .username(amqpLogin)
        .password(amqpPassword)
        .vhost("/"),
    )
    .replyTimeout(10000)
    .consumerThreadsCount(1)
    .usePersistentDeliveryMode
    .declare(queue(amqpQueue, durable = true, exclusive = false, autoDelete = false))
```

## Request-Reply Check

Messages carry the shared `OrderPayload` JSON body and `orderId` as `messageId`. `requestReply` matches responses via `messageId` and verifies `orderId` and `sku`.

Source: [src/test/scala/org/galaxio/performance/demo/showcase/cases/AmqpActions.scala](../../src/test/scala/org/galaxio/performance/demo/showcase/cases/AmqpActions.scala)

```scala
    amqp("AMQP order round trip").requestReply
      .queueExchange(amqpQueue)
      .replyExchange(amqpQueue)
      .textMessage("#{amqpPayload}")
      .contentType("application/json")
      .contentEncoding("UTF-8")
      .messageId("#{orderId}")
      .check(
        jsonPath("$.orderId").is("#{orderId}"),
        jsonPath("$.sku").is("#{sku}"),
      ),
```

## Parameters

| Property | Default | Compose network |
| --- | --- | --- |
| `amqpHost` | `localhost` | `rabbitmq` |
| `amqpPort` | `5672` | — |
| `amqpLogin` | `guest` | — |
| `amqpPassword` | `guest` | — |
| `amqpQueue` | `my_queue` | — |

The RabbitMQ management UI listens on `http://127.0.0.1:15672`. Credentials are for local runs only.
