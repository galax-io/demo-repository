# Gatling HTTP Demo Repository

Полноценный demo-репозиторий на шаблоне `galaxio template init gatling/scala-sbt`.

Проект собран как self-contained стенд:

- `Gatling + Scala + sbt` для HTTP нагрузочного сценария;
- `go-httpbin` как локальная тестовая HTTP цель;
- `InfluxDB 1.12.4` с приёмом метрик Gatling по Graphite;
- `Grafana 13.0.1` с автоматически подключенным datasource и demo dashboard.

## Структура проекта

```text
src/test/scala/org/galaxio/performance/demo/showcase/
  showcase.scala
  GatlingRunner.scala
  Debug.scala
  Stability.scala
  MaxPerformance.scala
  cases/HttpActions.scala
  feeders/HttpFeeders.scala
  scenarios/HttpScenario.scala
src/test/resources/
  gatling.conf
  logback.xml
  simulation.conf
  data/search-queries.csv
```

## Что делает сценарий

Сценарий имитирует простой пользовательский flow:

1. читает reference JSON endpoint;
2. выполняет поисковые GET-запросы с feeder-данными;
3. проверяет headers endpoint;
4. отправляет POST на order preview endpoint;
5. завершает flow health/status проверкой.

Все запросы идут в локальный `go-httpbin` контейнер по адресу `http://localhost:8080`.

## Требования

- Docker с Compose v2 (команда `docker compose`);
- JDK 17;
- sbt: нужную версию он берёт из `project/build.properties`.

## Быстрый старт

Поднять локальный стенд:

```bash
docker compose up -d
```

Проверить, что цель отвечает (ожидается `200`):

```bash
curl -s -o /dev/null -w '%{http_code}\n' http://localhost:8080/status/200
```

Запустить debug simulation:

```bash
sbt "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug"
```

Запустить stability simulation:

```bash
sbt "Gatling/testOnly org.galaxio.performance.demo.showcase.Stability"
```

Запустить max performance simulation:

```bash
sbt "Gatling/testOnly org.galaxio.performance.demo.showcase.MaxPerformance"
```

## Runtime параметры

Базовые значения лежат в [src/test/resources/simulation.conf](src/test/resources/simulation.conf).
Их можно переопределять JVM properties:

```bash
-DbaseUrl=http://localhost:8080
-Dintensity="60 rpm"
-DstagesNumber=3
-DrampDuration="30 seconds"
-DstageDuration="2 minutes"
-DtestDuration="10 minutes"
-Dpacing="1 second"
-DscenarioName="HTTP showcase flow"
```

## Мониторинг

Gatling настроен писать метрики в:

- console
- file reports
- Graphite endpoint `localhost:2003`

Локальные сервисы:

- target app: `http://localhost:8080`
- Grafana: `http://localhost:3000`
- InfluxDB HTTP API: `http://localhost:8086`
- Graphite TCP input: `localhost:2003`

Логин в Grafana:

- user: `admin`
- password: `admin`

После первого прогона simulation в Grafana будет доступен dashboard `Gatling Debug Overview`.

## Полезные команды

```bash
docker compose logs -f httpbin
docker compose logs -f influxdb
docker compose logs -f grafana
docker compose down
docker compose down -v
```
