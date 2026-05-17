# Galaxio CLI Demo Repository

Минимальный демо-репозиторий на базе проекта, сгенерированного `galaxio cli`.

В репозитории оставлено только то, что нужно для демонстрации:

- статическая landing page с описанием демо;
- `InfluxDB 1.12.4` с включенным приёмом метрик по протоколу Graphite;
- `Grafana 13.0.1` с автоматически подключенным datasource;
- скрипт для отправки тестовых метрик в Graphite endpoint.

## Стек

- `InfluxDB 1.12.4`
- `Grafana 13.0.1`
- `Graphite protocol` поверх TCP и UDP на порту `2003`

## Быстрый старт

```bash
docker compose up -d
./scripts/send-demo-metrics.sh
```

После запуска:

- Grafana: `http://localhost:3000`
- InfluxDB HTTP API: `http://localhost:8086`
- Graphite TCP/UDP input: `localhost:2003`

Логин в Grafana по умолчанию:

- user: `admin`
- password: `admin`

## Что настроено

- InfluxDB создаёт базу `graphite_demo`
- InfluxDB принимает Graphite-метрики по TCP и UDP
- шаблон Graphite преобразует метрики вида `demo.local.app-1.requests.value`
- Grafana автоматически поднимает datasource `InfluxDB Graphite Demo`

## Пример метрики

```text
demo.local.app-1.requests.value 120 1715961600
```

После применения шаблона она сохраняется как:

- measurement: `requests`
- tag `region=local`
- tag `host=app-1`
- field `value=120`

## Полезные команды

```bash
docker compose logs -f influxdb
docker compose logs -f grafana
docker compose down -v
```
