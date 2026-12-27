# Tutorial: Set Up the Demo Project

In this tutorial we will get the demo project, start PostgreSQL, Kafka, and RabbitMQ, and compile the simulations. The lessons on the protocol plugins begin where this page ends. We will not install Java or `sbt`: they are in the Galaxio runtime image.

## Before We Start

We need macOS or Linux with `git` and a running Docker. Let's check Docker Compose in a terminal:

```bash
docker compose version --short
```

The output is a version number, 2 or newer. If it is an error instead, start Docker and run the command again.

We keep this terminal open for the lessons as well.

## 1. Get the Project

```bash
git clone https://github.com/galax-io/demo-repository.git
cd demo-repository
mkdir -p src/test/scala/org/galaxio/performance/tutorial
chmod -R a+rwX .
```

The new directory `tutorial` is for the simulations we will write. The last command lets the container write its reports into the project.

## 2. Start the Systems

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

## 3. Compile the Project

We compile the simulations that are already in the project. This also downloads the plugins, so the lessons start faster:

```bash
docker compose run --rm runner 'umask 000 && sbt -batch Test/compile'
```

It takes a few minutes. The project is ready when the last line starts with `[success]`.

## 4. Make a Short Command

In the lessons we run a simulation many times. Let's give that long command a name:

```bash
simulate() {
  docker compose run --rm runner "umask 000 && sbt -batch ${*:2} 'Gatling/testOnly org.galaxio.performance.tutorial.$1'"
}
```

The command prints nothing. It lives in this terminal: in a new one, go to `demo-repository` and enter it again.

## What We Have Now

We have a compiled project next to three running systems. Now we can write a simulation:

- [Load-Test PostgreSQL with `gatling-jdbc-plugin`](jdbc.md)
- [Load-Test Kafka with `gatling-kafka-plugin`](kafka.md)
- [Load-Test RabbitMQ with `gatling-amqp-plugin`](amqp.md)

After the last lesson, `docker compose --profile all down -v` stops the systems and removes their data.
