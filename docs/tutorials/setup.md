# Tutorial: Set Up the Demo Project

In this tutorial we will get the demo project, start PostgreSQL, Kafka, and RabbitMQ, and compile the simulations in the Galaxio runtime image. The lessons on the Galaxio plugins begin where this page ends.

## Before We Start

We need macOS or Linux with `git`, a code editor, and a running Docker with Compose v2. Java, `sbt`, and `galaxio` are in the Galaxio image, so we do not install them. Let's check Docker in a terminal:

```bash
docker compose version
```

The output names version 2 or newer. If it is an error instead, start Docker and run the command again.

## 1. Get the Project

```bash
git clone https://github.com/galax-io/demo-repository.git
cd demo-repository
chmod -R a+rwX .
```

The last command lets the container write its results into the project. We open this directory in the editor: in the lessons we will add Scala files to it.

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

The service `runner` in `docker-compose.yml` is the Galaxio image with our project inside. We compile the project there:

```bash
docker compose run --rm runner 'umask 000 && sbt -batch Test/compile'
```

The first time, `sbt` downloads the libraries, the Galaxio plugins among them. The project is ready when the last line starts with `[success]`.

## Use Your Own Tools

The Galaxio image is a convenience, not a condition. The lessons work the same way with:

- **your own image** that has `bash`, JDK 17, and `sbt`: put its name into `image` of the service `runner` in `docker-compose.yml`;
- **your own JDK 17 and `sbt`**: run `sbt "Gatling/testOnly …"` in the project directory, without the `-D` address, because the defaults already point to `localhost`.

The report at the end of each run needs [`galaxio`](https://github.com/galax-io/galaxio-cli). Without it, leave out `&& galaxio report gatling` and open the HTML report of Gatling in `target/gatling`.

## What We Have Now

We have a compiled project next to the running systems. Now we can write a simulation:

- [Load-Test PostgreSQL with `gatling-jdbc-plugin`](jdbc.md)
- [Load-Test Kafka with `gatling-kafka-plugin`](kafka.md)
- [Load-Test RabbitMQ with `gatling-amqp-plugin`](amqp.md)
- [Simulate a Realistic Checkout with `gatling-picatinny`](checkout.md)
- [Read the Numbers of a Report](read-report.md)
- [Find the Maximum and Confirm Stability](limit.md)

After the last lesson, `docker compose --profile all down -v` stops the systems and removes their data.
