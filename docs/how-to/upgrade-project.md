# How to Upgrade a Project

Use this guide to move your own load test to newer versions of Gatling and the Galaxio plugins and to make sure that it still measures the same.

## 1. Find Your Line of Gatling

The line is the first two numbers of the Gatling version, for example 3.11. Look for the version of Gatling itself, not of its build plugin, which has numbers of its own:

| Build | Where |
| --- | --- |
| `sbt` | `gatling-charts-highcharts` and `gatling-test-framework` in `project/Dependencies.scala` or `build.sbt` |
| Maven | the version of `gatling-charts-highcharts` in `pom.xml` |
| Gradle | `gatlingVersion` in the block `gatling`; without it, the first three numbers of the plugin `io.gatling.gradle` |

## 2. Record a Run

Run your smallest simulation and keep its report. You need the names of the requests, their number, and the failures:

```bash
galaxio report gatling
```

Without `galaxio`, use the HTML report in the directory of the run.

## 3. Change All Versions Together

Take the versions from [Versions Tested Together](../reference/versions.md). Change Gatling, its build plugin, and every `gatling-*` library of Galaxio in one step: a library built for another line compiles, and the run ends with an error such as `NoSuchMethodError`. In Maven and Gradle the Galaxio libraries end in `_2.13`; the ready builds are [`examples/java-maven`](../../examples/java-maven/pom.xml) and [`examples/kotlin-gradle`](../../examples/kotlin-gradle/build.gradle.kts).

The set needs Java 17.

## 4. Replace What Is Gone

Go through the rows above your old line:

| Since | What changed | What to do |
| --- | --- | --- |
| 3.11 | `${name}` is no longer a variable; Gatling sends the text | Write `#{name}` |
| 3.11 | `heavisideUsers` is gone | Use `stressPeakUsers` |
| 3.11 | `WhiteList` and `BlackList` are gone | Use `AllowList` and `DenyList` |
| 3.12 | The Graphite writer is gone; the test stays green and sends no metrics | Remove `graphite` from `writers` in `gatling.conf` |
| 3.12 | `stopInjector` and `stopInjectorIf` have new names | Use `stopLoadGenerator` and `stopLoadGeneratorIf` |

The first and the fourth give no error. Look for them in the code, the request bodies, and the configuration:

```bash
grep -rnE '\$\{|graphite' src
```

Not every match is a mistake: `${...}` is right in `logback.xml` and in `.conf` files.

What changed in Picatinny is in its [migration guide](https://github.com/galax-io/gatling-picatinny/blob/main/docs/how-to/migrate-and-upgrade.md).

If you work with an AI agent, the skill `gatling-migration` of the [Galaxio plugins](https://github.com/galax-io/ai-plugins) goes through the same steps.

## 5. Compare the Runs

Run the same simulation again and compare it with the recorded run:

- the same names of requests, and the same number of each;
- no failures that were not there before;
- data still arrives wherever the test sends it besides the report.

Response times of one user say little. Compare them on a run under load, and mind that Gatling 3.13 counts percentiles in a new way: see [Read Simulation Results](read-results.md#percentile-differences-with-gatling-3135).
