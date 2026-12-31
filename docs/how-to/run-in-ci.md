# How to Run a Load Test in CI

Use this guide to run your own load test in GitHub Actions or GitLab CI against a service that is already deployed, to read its report there, and to stop the pipeline when a requirement is not met. If you have not done it before, start with the tutorial [Run a Load Test in GitHub Actions](../tutorials/ci.md).

The examples run in the Galaxio image, which has JDK 17, `sbt`, and `galaxio`. [Your own image](#use-your-own-image) works too. To check the image and pin it, see [Verify a Galaxio Image and Pin It in CI](verify-images.md).

## 1. Let the Test Decide

A simulation without assertions ends successfully even when every request fails, and the pipeline stays green. Give the simulation that you run in CI [requirements](../tutorials/requirements.md) or [plain Gatling assertions](../reference/assertions.md).

## 2. Add the Pipeline

Replace the address, the load, and the name of the simulation with yours.

**GitHub Actions.** Create `.github/workflows/load-test.yml`:

```yaml
name: load-test

on:
  workflow_dispatch:
    inputs:
      baseUrl:
        description: Address of the service
        default: https://staging.example.com
      intensity:
        description: Load
        default: 120 rpm

permissions:
  contents: read

concurrency: load-test

jobs:
  load-test:
    runs-on: ubuntu-latest
    timeout-minutes: 30
    container:
      image: galaxioteam/gatling-sbt-runtime:17-0.12.0
      options: --user root
    steps:
      - name: Get the project
        uses: actions/checkout@3d3c42e5aac5ba805825da76410c181273ba90b1 # v7.0.1

      - name: Run the test
        env:
          BASE_URL: ${{ inputs.baseUrl }}
          INTENSITY: ${{ inputs.intensity }}
        run: >-
          sbt -batch
          -DbaseUrl="$BASE_URL"
          -Dintensity="$INTENSITY"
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

Start it on the **Actions** tab, or from the terminal:

```bash
gh workflow run load-test.yml -f baseUrl=https://staging.example.com -f intensity="300 rpm"
```

`concurrency` keeps two runs from loading the service at the same time.

**GitLab CI.** Create `.gitlab-ci.yml`:

```yaml
variables:
  BASE_URL:
    value: https://staging.example.com
    description: Address of the service
  INTENSITY:
    value: 120 rpm
    description: Load

load-test:
  image:
    name: galaxioteam/gatling-sbt-runtime:17-0.12.0
    entrypoint: [""]
  rules:
    - if: $CI_PIPELINE_SOURCE == "web"
  timeout: 30 minutes
  resource_group: load-test
  script:
    - >-
      sbt -batch
      -DbaseUrl="$BASE_URL"
      -Dintensity="$INTENSITY"
      -DstageDuration="20 seconds"
      -DtestDuration="1 minute"
      "Gatling/testOnly org.galaxio.performance.myservice.Stability"
  after_script:
    - galaxio report gatling
  artifacts:
    when: always
    paths:
      - target/gatling
```

Start it with **New pipeline** and change the variables in the form. If GitLab refuses them, choose who may set them under **Settings → CI/CD → Variables**, in **Minimum role to use pipeline variables**. The report is at the end of the job log, the HTML report in the artifacts of the job.

To run the test after each deployment instead, change `on` in GitHub Actions or `rules` in GitLab CI, and place the job after the one that deploys.

## 3. Pass Passwords and Tokens

Do not write a secret as `-Dname=value`: anyone on the machine can read it in the list of processes. Let `src/test/resources/simulation.conf` read it from the environment, and remove the line with the default value:

```hocon
dbPassword = ${?DB_PASSWORD}
```

Then give the variable to the job. In GitHub Actions, add it to the `env` of the step **Run the test**:

```yaml
          DB_PASSWORD: ${{ secrets.DB_PASSWORD }}
```

In GitLab CI, add a masked variable `DB_PASSWORD` in **Settings → CI/CD → Variables**; the job sees it without any change.

## 4. Size the Runner

- Give the job more time than `testDuration`: the first run also downloads the libraries.
- Compare response times only between runs on the same kind of runner. Shared runners differ from each other, and the network to your service is part of every measurement.
- For a large load, use a runner of your own next to the service. If the runner has no free CPU, the test measures the runner.

## Use Maven or Gradle

Change the image, the command, and the directory of the report. In `galaxio report gatling`, name that directory when it is not `target/gatling`:

| Build | Image | Command | Report |
| --- | --- | --- | --- |
| Maven | `galaxioteam/gatling-maven-runtime:17-0.12.0` | `mvn -B gatling:test -Dgatling.simulationClass=org.galaxio.performance.myservice.Stability -DbaseUrl="$BASE_URL"` | `target/gatling` |
| Gradle | `galaxioteam/gatling-gradle-runtime:17-0.12.0` | `gradle --no-daemon gatlingRun --simulation org.galaxio.performance.myservice.Stability -DbaseUrl="$BASE_URL"` | `build/reports/gatling` |

## Use Your Own Image

Any image with JDK 17 and your build tool runs the test. In GitHub Actions you can also leave out `container` and install the JDK and `sbt` with the actions you already use.

The step with the report needs [`galaxio`](https://github.com/galax-io/galaxio-cli). Install it in your image, or leave the step out and use the HTML report.
