# Tutorial: Upgrade a Project to a Tested Set of Versions

In this tutorial we will take a load test written for Gatling 3.11, move it to Gatling 3.13 with the versions that Galaxio tests together, and compare the runs before and after. The old project is an earlier release of this repository, `v0.3.0`, and the versions come from the release `v0.4.0`.

## Before We Start

We need macOS or Linux with `git`, a code editor, and a running Docker with Compose v2. If the stand of another lesson is running, stop it first: both use the port 8080.

The test runs in the Galaxio image; [your own image or `sbt`](setup.md#use-your-own-tools) works as well.

## 1. Get the Old Project

```bash
git clone --branch v0.3.0 https://github.com/galax-io/demo-repository.git old-project
cd old-project
git switch -c upgrade
chmod -R a+rwX .
grep -E '[0-9]+\.[0-9]+\.[0-9]+' project/Dependencies.scala project/plugins.sbt
```

The last command prints the versions of the project, among them:

```text
project/Dependencies.scala:  ).map(_ % "3.11.5" % Test)
project/plugins.sbt:addSbtPlugin("io.gatling"    % "gatling-sbt"  % "4.18.4")
```

The first line is the version of Gatling itself, `3.11.5`.

## 2. Run the Test Before the Upgrade

We start the HTTP service of the project and run `Debug`, one user who goes through the whole scenario:

```bash
docker compose up -d httpbin
```

```bash
docker run --rm --platform linux/amd64 --network old-project_default \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.8.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://httpbin:8080 "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug" && galaxio report gatling'
```

```text
> GET /json                                                (OK=1      KO=0     )
> GET /get                                                 (OK=2      KO=0     )
> GET /headers                                             (OK=2      KO=0     )
> POST /anything/orders/preview                            (OK=1      KO=0     )
> GET /status/200                                          (OK=1      KO=0     )
tool        gatling 3.11.5
requests    7 (7 ok, 0 failed)
```

This is what we compare with later: five kinds of requests, seven in total, none failed.

## 3. Take the Tested Versions

The page [Versions Tested Together](../reference/versions.md) names the versions of every release. For our three libraries, the set of `v0.4.0` is:

| Library | Now | In the set |
| --- | --- | --- |
| Gatling | 3.11.5 | 3.13.5 |
| `gatling-sbt` | 4.18.4 | 4.19.1 |
| `gatling-picatinny` | 1.10.4 | 1.31.0 |

We change them together. We replace `project/Dependencies.scala`:

```scala
import sbt._

object Dependencies {
  lazy val gatling: Seq[ModuleID] = Seq(
    "io.gatling.highcharts" % "gatling-charts-highcharts",
    "io.gatling"            % "gatling-test-framework",
  ).map(_ % "3.13.5" % Test)

  lazy val gatlingPicatinny: Seq[ModuleID] = Seq("org.galaxio" %% "gatling-picatinny" % "1.31.0")
  lazy val janino: Seq[ModuleID]           = Seq("org.codehaus.janino" % "janino" % "3.1.12")
}
```

And we replace `project/plugins.sbt`:

```scala
addSbtPlugin("io.gatling"    % "gatling-sbt"  % "4.19.1")
addSbtPlugin("org.scalameta" % "sbt-scalafmt" % "2.6.2")
```

## 4. Look for What the New Gatling Dropped

A library that is gone gives an error. A setting that is gone can stay silent, so we look for it ourselves:

```bash
grep writers src/test/resources/gatling.conf
```

```text
    writers = [console, file, graphite]
```

The project sends its metrics to Graphite, and Gatling dropped that in 3.12. With this line the test would still pass, and the metrics would stop arriving without a message. We checked it: after the upgrade the test was green, and the database got nothing new.

We replace `src/test/resources/gatling.conf`:

```hocon
gatling {
  charting {
    indicators {
      lowerBound  = 200
      higherBound = 1000
      percentile1 = 50
      percentile2 = 75
      percentile3 = 95
      percentile4 = 99
    }
  }
  data {
    writers = [console, file]
  }
}
```

The writer `file` stays: both reports are made from its log.

## 5. Run the Test After the Upgrade

```bash
docker run --rm --platform linux/amd64 --network old-project_default \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.8.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://httpbin:8080 "Gatling/testOnly org.galaxio.performance.demo.showcase.Debug" && galaxio report gatling'
```

```text
> GET /json                          |    1 |    1 |    0
> GET /get                           |    2 |    2 |    0
> GET /headers                       |    2 |    2 |    0
> POST /anything/orders/preview      |    1 |    1 |    0
> GET /status/200                    |    1 |    1 |    0
tool        gatling 3.13.5
requests    7 (7 ok, 0 failed)
```

Notice that the table looks different, and the numbers are the same: the same five kinds of requests, seven in total, none failed. The new version measures the same test.

We did not touch the scenario, the requests, or the checks. Let's see the whole upgrade:

```bash
git --no-pager diff --stat
```

```text
 project/Dependencies.scala      | 4 ++--
 project/plugins.sbt             | 2 +-
 src/test/resources/gatling.conf | 9 +--------
 3 files changed, 4 insertions(+), 11 deletions(-)
```

## 6. Clean Up

We stop the service. The project with its reports stays:

```bash
docker compose down
```

## What We Have Now

We have a project on a set of versions that is tested together, and two runs that show the same test before and after. The finished files are in [`examples/tutorials/upgrade`](../../examples/tutorials/upgrade): we can compare them with ours.

To upgrade a project of your own, with Maven or Gradle or from another version, see [Upgrade a Project](../how-to/upgrade-project.md).
