# How-to: The Canary

The `canary` workflow answers one question: do the published Galaxio pieces still work together? It runs `Debug`, `Stability`, and `MaxPerformance` for every `-Dprotocols` value, and `MixedLoad` twice, with `http` and the `picatinny` Compose profile, inside the runtime image of the `runner` service, decodes each `simulation.log` with the `galaxio report gatling` that ships in that image, and writes a summary table to the run page.

It runs daily, by hand, and on a pull request whose change can reach it (forks and Dependabot included). No secret is needed.

## What a Pull Request Runs

`canary`, `examples`, and `new-project` ask `scripts/affected.sh` what the changed files can reach:

| Changed | What runs |
| --- | --- |
| text that no run reads, such as `README.md` or a reference page | none of the three, apart from the comparison of lesson code and versions |
| the page or the code of a lesson or of a how-to guide with code | the lessons that follow it, and for the CI and OpenAPI lessons their pipelines or project |
| a source under `src/test/scala/` | `canary`, and every lesson on the demo project, because lessons import its code |
| a stub under `stand/wiremock/` or `stand/catalog/` | `canary`, or the lesson on the maximum |
| the project in `schema-registry-sbt2/`, the version of its plugin included | `canary`, and the lessons that follow the Avro guide |
| an example under `examples/java-maven/` or `examples/kotlin-gradle/` | `examples` |
| the version of a Galaxio library or sbt plugin | the whole `canary`, `examples`, and the lessons that use it |
| a hook, or another workflow or script with checks of its own, such as `release.yml` or `candidate.sh` | none of the three |
| anything else, such as an image tag, another dependency, one of the three workflows, or a file the script does not know | everything |

To see the choice for a branch, run `bash scripts/affected.sh origin/main`. A new lesson is added to the list in that script.

A merge to `main` runs none of the three: the daily run checks `main` as a whole. Before a release, and before another repository takes a version from a commit of `main`, start `canary`, `examples`, and `new-project` by hand on `main`.

## What Makes It Red

`galaxio report gatling` prints numbers, not a verdict, and only `Debug` has assertions. The canary therefore judges each run itself:

| Verdict | Meaning |
| --- | --- |
| `ok` | requests were made and none failed |
| `failed-requests` | at least one request or check failed |
| `no-requests` | the simulation made no request |
| `no-returning-customers` | the second `MixedLoad` run did not find the sessions the first one saved |
| `sim-failed` | `sbt` exited with an error |
| `not-started` | no result directory appeared |
| `unreadable` | the report could not read the log |
| `missing` | the pair never ran, for example because a target did not become healthy |

## Run It Locally

The runtime image runs as UID `65532`, so the workspace must be writable first. `run` stops the stand and removes its volumes when it finishes.

```bash
chmod -R a+rwX .
```

```bash
bash scripts/canary.sh run http
```

```bash
bash scripts/canary.sh report target/canary
```

`report` also writes `target/canary/metrics.prom`. A protocol you did not run shows as `missing`, so the verdict after running one protocol is `failed`.

## Downloads

The runtime image does not hold everything this build needs, so `run` keeps what `sbt` downloads in `target/deps`, and CI caches that directory until a build file or the image tag changes. A failed resolution is tried three times, one and then two minutes apart, before the pairs of that protocol show as `missing`.

## A New Image Tag

The tag of the stand is written only in the `runner` service. The tutorial [Create a Project and Get Your First Report](../tutorials/first-report.md) runs outside this repository and names the tag itself. Renovate proposes a newer release as a pull request that changes both, together with new versions of the Galaxio libraries; the canary of that pull request runs in the new image, and the `new-project` workflow follows the tutorial. A move to another JDK (the leading number of the tag) is a manual change.

## Check a Product Before Its Release

The `candidate` workflow builds a commit of a Galaxio library or sbt plugin under a version that is published nowhere and runs the simulations on it. The product calls it for every commit of its `main` and for pull requests into `release/*`. To check another branch, start the CI of the product on it by hand.

| Product | What runs on the build |
| --- | --- |
| `gatling-picatinny` | every simulation of every protocol, and the Scala, Java, and Kotlin examples of the library in new projects of the released templates; on its pull requests into `main` only the examples (`examples-only`) |
| `gatling-kafka-plugin`, `gatling-jdbc-plugin`, `gatling-amqp-plugin` | every simulation of every protocol |
| `sbt-schema-registry-plugin` | the `kafka-avro` simulations, with the plugin of the build. A 1.x build goes into `project/`. A 2.x build runs on sbt 2 only, so the sbt 2 project in `schema-registry-sbt2/` takes it in place of the released 2.x and downloads the schema that the simulations on sbt 1 read |

It is red when the build fails, when the simulations or an example take another version of the product, and when a request fails or a simulation does not run. The log of the red job names the simulation and the request. Metrics are not sent.

If a failure was accidental, use **Re-run all jobs**: re-running only the failed jobs keeps the older revision of this repository.

To run it locally, name the product in `CANDIDATE_REPOSITORY`; without it the script checks `gatling-picatinny`:

```bash
export CANDIDATE_REPOSITORY=gatling-kafka-plugin
version=0.0.0-candidate-$(git -C ../gatling-kafka-plugin rev-parse HEAD)
chmod -R a+rwX . ../gatling-kafka-plugin
bash scripts/candidate.sh build ../gatling-kafka-plugin "$version"
bash scripts/candidate.sh use "$version"
bash scripts/canary.sh run kafka
bash scripts/canary.sh verdict kafka
```

The examples of `gatling-picatinny` need `galaxio` on the `PATH`: `bash scripts/candidate.sh example java-maven "$version"`. Delete `candidate.sbt` to go back to the released version. For the sbt plugin delete `project/candidate.sbt`, or `schema-registry-sbt2/project/candidate.sbt` for a 2.x build. With none of these files, `schema-registry-sbt2/` takes the released 2.x, and the `kafka-avro` simulations read the schema that it downloads, once it is the same as the one that 1.x downloaded.

`galaxio-cli` is checked before its release by the `candidate-cli` workflow, which it calls with its commit: a `galaxio` built from that commit creates a project from every template and runs it.

## Optional Delivery

The end-of-run numbers can be sent as Prometheus text to a metrics endpoint. The job reads two secrets from the `canary-metrics` environment, which must be limited to the `main` branch: `CANARY_METRICS_URL` (an `https://` address that accepts the Prometheus text format) and `CANARY_METRICS_TOKEN` (sent as a bearer token).

With neither secret the step is skipped. With only one of them, or when the endpoint refuses the request, the run is red with a delivery reason that is reported apart from the chain verdict. Pull requests never run this job.

## The Schedule Stopped

GitHub disables scheduled workflows of a public repository after 60 days without activity. Enable the workflow again on the Actions tab; manual runs and pull requests keep working, but nothing checks `main` as a whole until then.
