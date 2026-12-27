# How-to: The Canary

The `canary` workflow answers one question: do the published Galaxio pieces still work together? It runs `Debug`, `Stability`, and `MaxPerformance` for every `-Dprotocols` value, and `MixedLoad` twice, with `http` and the `picatinny` Compose profile, inside the runtime image of the `runner` service, decodes each `simulation.log` with the `galaxio report gatling` that ships in that image, and writes a summary table to the run page.

It runs daily, by hand, on every pull request (forks and Dependabot included) and on pushes to `main`. No secret is needed.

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

## Check `gatling-picatinny` Before Its Release

The `candidate` workflow builds a commit of `gatling-picatinny` under a version that is published nowhere, runs every simulation of every protocol on it, and runs the Scala, Java, and Kotlin examples of the library in new projects of the released templates. `gatling-picatinny` calls it for every commit of its `main` and for pull requests into `release/*`. On its pull requests into `main` it calls the workflow with `examples-only`, and only the examples run. To check another branch, start the CI of `gatling-picatinny` on it by hand.

It is red when the build fails, when the simulations or an example take another version of the library, and when a request fails or a simulation does not run. The log of the red job names the simulation and the request. Metrics are not sent.

If a failure was accidental, use **Re-run all jobs**: re-running only the failed jobs keeps the older revision of this repository.

To run it locally, with `galaxio` on the `PATH` for the examples:

```bash
version=0.0.0-candidate-$(git -C ../gatling-picatinny rev-parse HEAD)
chmod -R a+rwX . ../gatling-picatinny
bash scripts/candidate.sh build ../gatling-picatinny "$version"
bash scripts/candidate.sh use "$version"
bash scripts/canary.sh run http
bash scripts/canary.sh verdict http
bash scripts/candidate.sh example java-maven "$version"
```

Delete `candidate.sbt` to go back to the released library.

## Optional Delivery

The end-of-run numbers can be sent as Prometheus text to a metrics endpoint. The job reads two secrets from the `canary-metrics` environment, which must be limited to the `main` branch: `CANARY_METRICS_URL` (an `https://` address that accepts the Prometheus text format) and `CANARY_METRICS_TOKEN` (sent as a bearer token).

With neither secret the step is skipped. With only one of them, or when the endpoint refuses the request, the run is red with a delivery reason that is reported apart from the chain verdict. Pull requests never run this job.

## The Schedule Stopped

GitHub disables scheduled workflows of a public repository after 60 days without activity. Enable the workflow again on the Actions tab; manual runs and pushes keep working meanwhile.
