# Tutorial: Load PostgreSQL, Kafka, and RabbitMQ and Check Delivery

In this tutorial we will send orders through PostgreSQL, Kafka, and RabbitMQ, prove that every order arrived, and then break the delivery on purpose to see the test catch it. We will not install Java or `sbt`: the test runs in the Galaxio runtime image.

## Before We Start

We need macOS or Linux with `git` and a running Docker. Let's check Docker Compose in a terminal:

```bash
docker compose version --short
```

The output is a version number, 2 or newer. If it is an error instead, start Docker and run the command again.

We type every command of this tutorial in this same terminal.

## 1. Get the Project

```bash
git clone https://github.com/galax-io/demo-repository.git
cd demo-repository
chmod -R a+rwX .
```

The last command lets the test container write its reports into the project directory.

## 2. Start the Three Systems

```bash
docker compose --profile jdbc --profile kafka --profile amqp up -d --wait
docker compose ps --format '{{.Service}}: {{.State}}'
```

The first start takes a few minutes, because Docker downloads the images. The list at the end should contain these lines:

```text
kafka: running
postgres: running
rabbitmq: running
```

Notice two more services in the list: `httpbin` and `schema-registry` belong to the same stand. We leave them alone.

## 3. Send One Order Through Each System

The test runs next to the three systems, so we tell it their names once and keep them in a variable:

```bash
targets='-DdbUrl=jdbc:postgresql://postgres:5432/postgres -DkafkaUrl=kafka:19092 -DamqpHost=rabbitmq'
```

`Debug` is the smallest simulation: one user for each system.

```bash
docker compose run --rm runner "umask 000 && sbt -batch $targets -Dprotocols=jdbc,kafka,amqp \
  'Gatling/testOnly org.galaxio.performance.demo.showcase.Debug'"
```

The first run takes a few minutes: `sbt` downloads the libraries and compiles the project. Wait until the output ends with lines like these:

```text
JDBC SELECT order: count of successful events is greater than or equal to 1.0 : true (actual : 1.0)
Kafka order round trip: count of successful events is greater than or equal to 1.0 : true (actual : 1.0)
AMQP order round trip: count of successful events is greater than or equal to 1.0 : true (actual : 1.0)
[info] Simulation Debug successful.
```

Notice the names of the requests. The test does not stop at sending: it reads the order back from the table, the topic, and the queue, and [compares it with what it sent](../reference/checks.md).

## 4. Find the Order in PostgreSQL

Let's not take the test's word for it, and look into the database ourselves:

```bash
docker compose exec postgres psql -U postgres -c 'SELECT * FROM demo_orders'
```

```text
               order_id               |      sku       | quantity
--------------------------------------+----------------+----------
 f3462f1f-eb94-463c-96ba-2461567ee7ce | sku-OGpkujSde2 |        3
(1 row)
```

This is our order. Your values will differ, because the test invents a new order for every user.

## 5. Put the Systems Under Load

`Stability` runs the same scenarios with more users: their number grows for 15 seconds and then stays at one new user per second for 30 seconds, for each system.

```bash
docker compose run --rm runner "umask 000 && sbt -batch $targets -Dprotocols=jdbc,kafka,amqp \
  'Gatling/testOnly org.galaxio.performance.demo.showcase.Stability' && galaxio report gatling"
```

While it runs, Gatling prints its progress every few seconds. In the last of these tables we find our requests, with the columns total, successful, and failed:

```text
> JDBC CREATE TABLE                                         |         1 |         1 |         0
> AMQP order round trip                                     |        37 |        37 |         0
> JDBC INSERT order                                         |        37 |        37 |         0
> JDBC SELECT order                                         |        37 |        37 |         0
> Kafka order round trip                                    |        37 |        37 |         0
```

After it comes the report of `galaxio`:

```text
requests    149 (149 ok, 0 failed)
```

If one `AMQP order round trip` failed, see [Reply Timeout in RabbitMQ](../how-to/troubleshoot.md#reply-timeout-in-rabbitmq), and go on with the next step.

## 6. Count What Arrived

We sent 1 order with `Debug` and 37 with `Stability`, so each system should have received 38. We ask PostgreSQL first:

```bash
docker compose exec postgres psql -U postgres -c 'SELECT count(*) FROM demo_orders'
```

```text
 count
-------
    38
(1 row)
```

Now Kafka. The last number is how many messages the topic `myTopic` holds:

```bash
docker compose exec kafka /opt/kafka/bin/kafka-get-offsets.sh --bootstrap-server localhost:9092 --topic myTopic
```

```text
myTopic:0:38
```

And RabbitMQ:

```bash
docker compose exec rabbitmq rabbitmqctl -q list_queues name messages
```

```text
name      messages
my_queue  0
```

Notice the `0`. A topic keeps its messages, but a queue gives each message away once: the test has already taken all of them back.

## 7. Break the Delivery

What if a system accepts an order and stores something else? Let's cause exactly that. We make the test write `wrong` into the table in place of the article number:

```bash
actions=src/test/scala/org/galaxio/performance/demo/showcase/cases/JdbcActions.scala
sed -i.bak 's/"sku"      -> "#{sku}"/"sku"      -> "wrong"/' "$actions"
git --no-pager diff "$actions"
```

The difference is one line:

```text
-        "sku"      -> "#{sku}",
+        "sku"      -> "wrong",
```

We run `Debug` again, this time only for PostgreSQL, and print the exit code if the run fails:

```bash
docker compose run --rm runner "umask 000 && sbt -batch $targets -Dprotocols=jdbc \
  'Gatling/testOnly org.galaxio.performance.demo.showcase.Debug'" || echo "exit code: $?"
```

This time the test fails:

```text
> allRecords.find.transform.is(sku-DWhHeXuTJO:1), but actually found wrong:1                                  1   (100%)
JDBC SELECT order: count of successful events is greater than or equal to 1.0 : false (actual : 0.0)
[error] Simulation Debug failed.
exit code: 1
```

Notice the first line: it names the value we sent and the value we found. PostgreSQL accepted the order without an error, and only reading it back showed that the order was wrong.

## 8. Repair It

We bring the file back and run the same test:

```bash
git restore "$actions"
rm "$actions.bak"
docker compose run --rm runner "umask 000 && sbt -batch $targets -Dprotocols=jdbc \
  'Gatling/testOnly org.galaxio.performance.demo.showcase.Debug'"
```

```text
JDBC SELECT order: count of successful events is greater than or equal to 1.0 : true (actual : 1.0)
[info] Simulation Debug successful.
```

## 9. Clean Up

We stop the systems and remove their data. The project and its reports stay:

```bash
docker compose --profile all down -v
```

## What We Have Now

We have loaded a database and two message brokers with one project, counted the orders in the systems themselves, and seen the test fail when an order arrived wrong.

To send the load to your own systems, see [Override Parameters at Runtime](../how-to/override-parameters.md). The requests and their settings are described in [JDBC Protocol](../reference/jdbc.md), [Kafka Protocol](../reference/kafka.md), and [AMQP Protocol](../reference/amqp.md).
