# Tutorial: Create a Project and Get Your First Report

In this tutorial we will create a load-test project with the `galaxio` CLI, run it against a small HTTP service, and read the report. We will not install Java or `sbt`: the test runs in the Galaxio runtime image.

## Before We Start

We need macOS or Linux with `curl` and a running Docker. Let's check Docker in a terminal:

```bash
docker version --format '{{.Server.Version}}'
```

The output is a version number. If it is an error instead, start Docker and run the command again.

We type every command of this tutorial in this same terminal.

## 1. Install `galaxio`

```bash
curl -fsSL https://raw.githubusercontent.com/galax-io/galaxio-cli/main/scripts/install.sh | sh
export PATH="$HOME/.local/bin:$PATH"
galaxio version
```

The last line of the output names the installed version:

```text
galaxio 0.23.0 (commit 75228c7, built 2026-12-26T08:01:37Z)
```

Your version can be newer.

## 2. Create the Project

```bash
galaxio template init gatling/scala-sbt --set Name=orders-api -d ./perf-tests
cd perf-tests
ls
```

The output should look like this:

```text
Rendered gatling/scala-sbt to /home/you/perf-tests (18 files)
LICENSE
README.md
build.sbt
project
src
```

Notice that we now have a complete Gatling project. We will not change a single file in it.

## 3. Start a Service to Test

We start `go-httpbin`, a small HTTP service, and give it a Docker network, so that the test can reach it by the name `orders-api`:

```bash
docker network create perf-tests
docker run -d --name orders-api --network perf-tests mccutchen/go-httpbin:2.22.1
docker ps --filter name=orders-api --format '{{.Names}}: {{.State}}'
```

After the download, the last line should be:

```text
orders-api: running
```

## 4. Run the Test

`Debug` is the smallest simulation of the project: one user sends one request. First we let the container write into the project directory, then we run the simulation:

```bash
chmod -R a+rwX .
docker run --rm --network perf-tests \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.12.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://orders-api:8080 "Gatling/testOnly org.galaxio.performance.myservice.Debug"'
```

The first run takes a few minutes: Docker downloads the image, and `sbt` downloads the libraries and compiles the project. Wait until the output ends with lines like these:

```text
Global: count of failed events is less than or equal to 0.0 : true (actual : 0.0)
Global: count of successful events is greater than or equal to 1.0 : true (actual : 1.0)
[info] Simulation Debug successful.
[info] Simulation(s) execution ended.
```

Notice the two lines that start with `Global`: the project checks by itself that no request failed and that at least one succeeded.

The Galaxio image is not required: your own image with `bash`, JDK 17, and `sbt` works as well, with `--entrypoint /bin/bash` and `-c` before the command.

If the output says `Simulation Debug failed` instead, the service is probably not running: repeat the `docker ps` command from step 3.

## 5. Read the Report

```bash
galaxio report gatling
```

`galaxio` finds the newest run in `target/gatling` and prints its report:

```text
run         org.galaxio.performance.myservice.Debug
id          org.galaxio.performance.myservice.Debug
started     2026-12-27T00:10:50.202Z
tool        gatling 3.13.5
log         binary, target/gatling/debug-20261227001050202/simulation.log
found by    newest
span        2026-12-27T00:10:51.257Z .. 2026-12-27T00:10:51.310Z (53ms)
requests    1 (1 ok, 0 failed)
groups      0 traversals
users       2 events
errors      0
assertions  2 payloads the run declared

1 request · 1 req/s      ✓ 1 ok · 100 % · 1/s      ✗ 0 failed · 0 % · 0/s

response time, ms       min   mean    std    p50    p75    p95    p99    max
all                      21     21      0     21     21     21     21     21
✓ ok                     21     21      0     21     21     21     21     21
✗ failed                  -      -      -      -      -      -      -      -

████████████████████    100 %     1  ok under 800 ms
░░░░░░░░░░░░░░░░░░░░      0 %     0  ok 800 to 1200 ms
░░░░░░░░░░░░░░░░░░░░      0 %     0  ok 1200 ms and over
░░░░░░░░░░░░░░░░░░░░      0 %     0  failed

times in ms · percentiles are galaxio's t-digest estimates, interpolated
```

Your times will differ. Notice the line `requests    1 (1 ok, 0 failed)`: our request reached the service and got the answer the test expects.

Gatling wrote a report with charts as well. Let's print its path and open that file in a browser:

```bash
ls "$PWD"/target/gatling/*/index.html
```

```text
/home/you/perf-tests/target/gatling/debug-20261227001050202/index.html
```

## 6. Read the Numbers of a Load

One request says little about a service. `Stability`, another simulation of the project, sends a steady load: we ask for 10 customers per second for 20 seconds.

```bash
docker run --rm --network perf-tests \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.12.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://orders-api:8080 -Dintensity="10 rps" -DstageDuration="20 seconds" -DtestDuration="1 minute" "Gatling/testOnly org.galaxio.performance.myservice.Stability"'
galaxio report gatling
```

```text
[info] Simulation Stability successful.
requests    205 (205 ok, 0 failed)
response time, ms       min   mean    std    p50    p75    p95    p99    max
all                       0      3      5      1      2      8     10     70
```

Now every number of the line `all` tells us something:

| Column | What it says |
| --- | --- |
| `p50` | half of the customers waited no longer than this |
| `p95` | 95 of 100 waited no longer than this; the other five waited longer |
| `max` | the longest wait of all, often the very first request |
| `mean` | the average |

Notice that the average is higher than `p50`: a few slow answers pull it up. With slower services this misleads. If nine orders take 3 ms and the tenth takes a second, the average is about 100 ms, and nobody waited that long. So we decide by the percentiles, not by the average.

We can ask for other percentiles, and for the share of customers who waited too long. The test does not run again: `galaxio` reads the last run as often as we like.

```bash
galaxio report gatling --percentiles 50,90,99.9 --bounds 500,1000
```

```text
response time, ms       min   mean    std    p50    p90  p99.9    max
████████████████████    100 %   205  ok under 500 ms
```

This is a sentence that everybody understands: all customers got their answer within half a second.

## 7. Clean Up

We stop the service and remove its network. The project and its reports stay:

```bash
docker rm -f orders-api
docker network rm perf-tests
```

```text
orders-api
perf-tests
```

## What We Have Now

We have a load-test project of our own in `perf-tests`, two successful runs, and we can read their reports.

The next lesson is [Turn an OpenAPI Description into a Load Test](openapi.md): there we generate the requests of a project from an API description. With the project we have now, we can also [run the test in GitHub Actions](ci.md) or [add a scenario with an AI agent](agent.md). To start the project of the next service from this one, [make your team's own template](own-template.md). To run a larger, ready-made project instead, see the [Quick Start of the demo](../../README.md#quick-start-in-the-runtime-image).

To turn a sentence like "within half a second" into a rule that the test checks by itself, see [Set Requirements and Get a Verdict](requirements.md). To find out which requests are slow, see [Read Simulation Results](../how-to/read-results.md).
