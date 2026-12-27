# Tutorial: Your First Run

In this tutorial you will clone `demo-repository`, start the default local HTTP target (`go-httpbin`), run the `Debug` simulation, and inspect the result with both Gatling's HTML report and `galaxio report gatling`.

## Prerequisites

- `git`
- Docker with Compose v2 (`docker compose`)
- JDK 17, `sbt`, and `galaxio` (`0.21.0` or newer) — or skip these and follow [Run in the Runtime Image](../how-to/run-in-runtime-image.md)

## 1. Clone the Repository

```bash
git clone https://github.com/galax-io/demo-repository.git
cd demo-repository
```

## 2. Start the Base HTTP Stand

Start the stand without any profile flags:

```bash
docker compose up -d --wait
docker compose ps
```

Only `httpbin` starts, bound to `127.0.0.1:8080`. No database, broker, or dashboard container is launched.

## 3. Run the `Debug` Simulation

Run `Debug` with the default `http` protocol:

```bash
sbt "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
```

Expected outcome:

- One virtual user executes `GET /json`, two iterations of `GET /get` and `GET /headers`, `POST /anything/orders/preview`, and `GET /status/200`.
- Assertions verify zero failed requests and at least one successful `POST /anything/orders/preview`.
- `sbt` exits with code `0`.

## 4. Inspect Both Reports

Gatling writes a timestamped directory under `target/gatling/`.

1. Open `target/gatling/<run>/index.html` in your browser to view the native Gatling HTML report.
2. Run `galaxio report gatling` from the repository root to decode `simulation.log` in the terminal:

```bash
galaxio report gatling
```

To also generate `<run>/js/stats.json`:

```bash
galaxio report gatling -o stats --overwrite
```

## 5. Stop the Stand

```bash
docker compose down -v
```

## Next Steps

- Load a database and two brokers in the next lesson, [Load PostgreSQL, Kafka, and RabbitMQ and Check Delivery](check-delivery.md).
- Try Schema Registry and Avro in [Register, Download, and Evolve Avro Schemas](../how-to/avro-schema-registry.md).
- Run without host JDK or `sbt` using [Run in the Runtime Image](../how-to/run-in-runtime-image.md).
