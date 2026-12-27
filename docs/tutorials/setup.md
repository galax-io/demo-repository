# Tutorial: Set Up the Demo Project

In this tutorial we will get the demo project, start PostgreSQL, Kafka, and RabbitMQ, and compile the simulations. The lessons on the protocol plugins begin where this page ends.

## Before We Start

We need `git`, Docker with Compose v2, [JDK 17](https://adoptium.net/temurin/releases/?version=17), and [`sbt`](https://www.scala-sbt.org/download/). Let's check them in a terminal:

```bash
git --version
docker compose version
java -version
sbt --version
```

Each command prints a version. For Java it starts with `17`.

## 1. Get the Project

```bash
git clone https://github.com/galax-io/demo-repository.git
cd demo-repository
```

We open this directory in an editor or an IDE: in the lessons we will add Scala files to it.

## 2. Start the Systems

```bash
docker compose --profile all up -d --wait
docker compose ps --format '{{.Service}}: {{.State}}'
```

The first start takes a few minutes, because Docker downloads the images. The list at the end should contain these lines:

```text
kafka: running
postgres: running
rabbitmq: running
```

## 3. Compile the Project

```bash
sbt Test/compile
```

The first time, `sbt` downloads the libraries, the Galaxio plugins among them. The project is ready when the last line starts with `[success]`.

## What We Have Now

We have a compiled project next to the running systems. Now we can write a simulation:

- [Load-Test PostgreSQL with `gatling-jdbc-plugin`](jdbc.md)
- [Load-Test Kafka with `gatling-kafka-plugin`](kafka.md)
- [Load-Test RabbitMQ with `gatling-amqp-plugin`](amqp.md)

After the last lesson, `docker compose --profile all down -v` stops the systems and removes their data.
