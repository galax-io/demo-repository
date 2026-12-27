# Tutorial: Run a Load Test in GitHub Actions

In this tutorial we will give a load test two requirements, run it on every push to GitHub, and read its report on the page of the run. Then we will ask for the impossible and see the run turn red.

We continue where [Create a Project and Get Your First Report](first-report.md) ended: the project is in `perf-tests`, and our terminal is in that directory.

## Before We Start

We need everything from the first lesson, and also `git`, a [GitHub](https://github.com) account, and the [GitHub CLI](https://cli.github.com), signed in with `gh auth login`.

## 1. Write the Requirements

A test in CI has to decide by itself whether the result is good. We create `src/test/resources/nfr/orders.yaml`:

```yaml
apiVersion: opennfr.io/v1
kind: RequirementSet
metadata:
  name: orders

spec:
  requirements:
    - name: whole-run
      selector: {}
      criteria:
        - {displayName: enough requests, aggregation: count, op: gte, threshold: 30, unit: "{request}"}
        - {displayName: no errors, bad: {error.type: "*"}, aggregation: rate, op: lt, threshold: 1, unit: "%"}
        - {displayName: fast for 99%, metric: loadtest.request.duration, aggregation: p99, op: lt, threshold: 1000, unit: ms}
```

We connect the file to the simulation. We replace `src/test/scala/org/galaxio/performance/myservice/Stability.scala`:

```scala
package org.galaxio.performance.myservice

import io.gatling.core.Predef._
import org.galaxio.gatling.assertions.opennfr.OpenNfrAssertions
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.performance.myservice.scenarios._

class Stability extends Simulation {
  val injector = Seq(
    rampUsersPerSec(0) to intensity during rampDuration,
    constantUsersPerSec(intensity) during stageDuration,
  )

  org.galaxio.gatling.utils.Utility.banner(injector)

  setUp(
    HttpScenario().inject(
      injector,
    ),
  ).protocols(
    httpProtocol,
  ).maxDuration(testDuration)
    .assertions(OpenNfrAssertions.fromYaml("src/test/resources/nfr/orders.yaml"))

}
```

The only new lines are the import of `OpenNfrAssertions` and `.assertions(...)`.

## 2. Try It Here First

We start the service again and run the test the way we did in the first lesson. This time we also set the load, two requests per second for twenty seconds:

```bash
docker network create perf-tests
docker run -d --name orders-api --network perf-tests mccutchen/go-httpbin:2.22.1
chmod -R a+rwX .
docker run --rm --platform linux/amd64 --network perf-tests \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.8.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://orders-api:8080 -Dintensity="120 rpm" -DstageDuration="20 seconds" -DtestDuration="1 minute" "Gatling/testOnly org.galaxio.performance.myservice.Stability"'
```

At the end we find a line for each requirement:

```text
Global: count of all events is greater than or equal to 30.0 : true (actual : 41.0)
Global: percentage of failed events is less than 1.0 : true (actual : 0.0)
Global: 99th percentile of response time is less than 1000.0 : true (actual : 26.0)
[info] Simulation Stability successful.
```

The test works on our machine, so we can hand it over. We stop the service here:

```bash
docker rm -f orders-api
docker network rm perf-tests
```

## 3. Write the Workflow

We create `.github/workflows/load-test.yml`:

```yaml
name: load-test

on: push

permissions:
  contents: read

jobs:
  load-test:
    runs-on: ubuntu-latest
    timeout-minutes: 15
    container:
      image: galaxioteam/gatling-sbt-runtime:17-0.8.0
      options: --user root
    services:
      orders-api:
        image: mccutchen/go-httpbin:2.22.1
    steps:
      - name: Get the project
        uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1

      - name: Run the test
        run: >-
          sbt -batch
          -DbaseUrl=http://orders-api:8080
          -Dintensity="120 rpm"
          -DstageDuration="20 seconds"
          -DtestDuration="1 minute"
          "Gatling/testOnly org.galaxio.performance.myservice.Stability"

      - name: Show the report on the page of the run
        if: ${{ !cancelled() }}
        run: |
          {
            echo '```text'
            galaxio report gatling
            echo '```'
          } >> "$GITHUB_STEP_SUMMARY"

      - name: Keep the HTML report
        if: ${{ !cancelled() }}
        uses: actions/upload-artifact@cf430e030ddbb5b0abf93d22962f4752f3646cd9 # v7.0.2
        with:
          name: gatling-report
          path: target/gatling
```

Notice that we know every piece already: the image, the service `orders-api`, the `sbt` command, and `galaxio report gatling` are the ones we typed ourselves. `!cancelled()` shows and keeps the report of a failed test as well.

## 4. Push the Project

We put the project under `git` and create a private repository for it:

```bash
git init -b main
git add .
git commit -m "Load test of the orders API"
gh repo create perf-tests --private --source . --push
```

If GitHub refuses the push because of the `workflow` scope, we run `gh auth refresh -s workflow` and then `git push -u origin main`.

The push started the test. We follow it in the terminal:

```bash
gh run watch
```

We choose the run and wait a few minutes, until each step has a check mark. Now we open its page in the browser:

```bash
gh run view --web
```

Under **load-test summary** we see the same report that `galaxio` printed in our terminal, with the line `requests    41 (41 ok, 0 failed)`. Under **Artifacts** there is `gatling-report`: we download it, unpack it, and open `index.html` to see the charts.

## 5. Ask for the Impossible

Will CI really stop us? In `src/test/resources/nfr/orders.yaml` we change the threshold of `fast for 99%` from `1000` to `1`: now 99% of the answers have to take less than one millisecond. We push the change and follow the run:

```bash
git commit -am "Require answers within one millisecond"
git push
gh run watch
```

This time the step **Run the test** has a cross, and the run is red. We look at what the step says:

```bash
gh run view --log-failed
```

Among its last lines is the requirement that was not met:

```text
Global: 99th percentile of response time is less than 1.0 : false (actual : 24.0)
[error] Simulation Stability failed.
```

Notice that the report is on the page of this run too: when a test fails, that is when we need it most.

## 6. Make It Green Again

We take the change back, and the next run is green:

```bash
git revert --no-edit HEAD
git push
gh run watch
```

## What We Have Now

We have a repository that tests the service on every push, shows the report on the page of the run, and turns red when a requirement is not met. The finished files are in [`examples/tutorials/ci`](../../examples/tutorials/ci): we can compare them with ours.

To do the same for a project and a service of your own, in GitHub Actions or GitLab CI, see [Run a Load Test in CI](../how-to/run-in-ci.md). More on requirements is in the lesson [Set Requirements and Get a Verdict](requirements.md).

If you no longer need the repository, delete it on its page on GitHub, under **Settings**.
