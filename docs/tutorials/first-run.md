# Tutorial: Your First Run

In this tutorial you will clone `demo-repository`, start the default local HTTP target (`go-httpbin`), run the `Debug` simulation, and inspect the result with both Gatling's HTML report and `galaxio report gatling`.

## Prerequisites

- `git`
- Docker with Compose v2 (`docker compose`)

Java, `sbt`, and `galaxio` are in the Galaxio runtime image. You can use [your own image or `sbt`](setup.md#use-your-own-tools) instead.

## 1. Clone the Repository

```bash
git clone https://github.com/galax-io/demo-repository.git
cd demo-repository
chmod -R a+rwX .
```

The last command lets the container write its results into the project.

## 2. Start the Base HTTP Stand

Start the stand without any profile flags:

```bash
docker compose up -d --wait
docker compose ps
```

Only `httpbin` starts, bound to `127.0.0.1:8080`. No database, broker, or dashboard container is launched.

## 3. Run the `Debug` Simulation

Run `Debug` with the default `http` protocol in the Galaxio image:

```bash
docker compose run --rm runner \
  'umask 000 && sbt -batch -DbaseUrl=http://httpbin:8080 "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"'
```

Expected outcome:

- One virtual user executes `GET /json`, two iterations of `GET /get` and `GET /headers`, `POST /anything/orders/preview`, and `GET /status/200`.
- Assertions verify zero failed requests and at least one successful `POST /anything/orders/preview`.
- `sbt` exits with code `0`.

## 4. Inspect Both Reports

Gatling writes a timestamped directory under `target/gatling/`.

1. Open `target/gatling/<run>/index.html` in your browser to view the native Gatling HTML report.
2. Run `galaxio report gatling` in the same image to decode `simulation.log` in the terminal:

```bash
docker compose run --rm runner 'galaxio report gatling'
```

To also generate `<run>/js/stats.json`:

```bash
docker compose run --rm runner 'umask 000 && galaxio report gatling -o stats --overwrite'
```

## 5. Stop the Stand

```bash
docker compose down -v
```

## Next Steps

- Write your own simulations for PostgreSQL, Kafka, and RabbitMQ: start with [Set Up the Demo Project](setup.md).
- Try Schema Registry and Avro in [Register, Download, and Evolve Avro Schemas](../how-to/avro-schema-registry.md).
- Learn more about the image in [Run in the Runtime Image](../how-to/run-in-runtime-image.md).
