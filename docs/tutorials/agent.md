# Tutorial: Add a Scenario with an AI Agent

In this tutorial we will ask an AI agent to add a PostgreSQL scenario to a load test, with the plugin `galaxio-gatling` that teaches it how Galaxio projects are built. The agent writes and runs the code; we read what it changed and decide whether to keep it.

We continue where [Create a Project and Get Your First Report](first-report.md) ended: `galaxio` is installed, and our terminal is in `perf-tests`.

## Before We Start

We need everything from the first lesson, and also `git` and [Claude Code](https://code.claude.com/docs/en/setup), where we are signed in. The plugin works in Codex and Cursor as well; how to install it there is in the [`README` of the Galaxio plugins](https://github.com/galax-io/ai-plugins#install).

## 1. Create a Project for a Database

We go one directory up and create a second project, this time with the JDBC plugin in it:

```bash
cd ..
galaxio template init gatling/scala-sbt --set Name=orders-db --set JdbcPluginEnabled=true -d ./orders-db
cd orders-db
```

```text
Rendered gatling/scala-sbt to /home/you/orders-db (20 files)
```

We commit it before the agent touches it. Later this will show us exactly what the agent changed:

```bash
git init -b main
git add .
git commit -m "New project"
git status --short
```

The last command prints nothing: there are no changes yet.

## 2. Start the Service and the Database

```bash
docker network create perf-tests
docker run -d --name orders-api --network perf-tests mccutchen/go-httpbin:2.22.1
docker run -d --name orders-db --network perf-tests -e POSTGRES_PASSWORD=postgres postgres:19.0
docker ps --filter network=perf-tests --format '{{.Names}}: {{.State}}'
```

```text
orders-api: running
orders-db: running
```

## 3. See the Test Work

We run `Debug` before we change anything, so that we know that the project is healthy:

```bash
chmod -R a+rwX .
docker run --rm --platform linux/amd64 --network perf-tests \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.8.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://orders-api:8080 -DdbUrl=jdbc:postgresql://orders-db:5432/postgres "Gatling/testOnly org.galaxio.performance.myservice.Debug" && galaxio report gatling'
```

```text
Global: count of failed events is less than or equal to 0.0 : true (actual : 0.0)
Global: count of successful events is greater than or equal to 1.0 : true (actual : 2.0)
requests    2 (2 ok, 0 failed)
```

The two requests are the examples of the template: `GET /` and `create table`.

## 4. Install the Plugin

```bash
claude plugin marketplace add galax-io/ai-plugins
claude plugin install galaxio-gatling@galaxio
```

## 5. Give the Agent a Task

We start Claude Code in the directory of the project:

```bash
claude
```

We send it this message:

```text
Add a scenario that saves an order to PostgreSQL and checks it:
- the table is orders (id varchar(36), sku varchar(64), quantity int); create it if it does not exist;
- insert an order with generated data, read it back by its id, and check the sku and the quantity;
- run it in Debug and Stability next to the HTTP scenario, in place of the example JDBC scenario.
Change nothing else.

Java and sbt are not installed here. Run the test in Docker:

docker run --rm --platform linux/amd64 --network perf-tests \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.8.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://orders-api:8080 -DdbUrl=jdbc:postgresql://orders-db:5432/postgres "Gatling/testOnly org.galaxio.performance.myservice.Debug" && galaxio report gatling'

Run Debug until it passes, and show me the report.
```

Notice three things in it: what to check, what to leave alone, and how to run the test. Without the last one the agent cannot find its own mistakes.

The agent asks before it edits files or runs `docker`. We read each command and allow it.

With version `2.4.0` of the plugin, the first run usually ends with a compilation error:

```text
not found: value Columns
```

We expected the code to compile at once, but the plugin does not tell the agent which import `Columns` needs. A fix is planned. Until then we let the agent go on: it finds the import `org.galaxio.gatling.jdbc.actions.actions.Columns` by itself and runs the test again.

When the agent has finished, its report names the new requests next to `GET /`, and none has failed. We leave Claude Code with `/exit`.

## 6. Read What Changed

An agent's word is not a result, so we look ourselves:

```bash
git status --short
git diff
```

The names can differ, but the list should look like this:

```text
 M src/test/scala/org/galaxio/performance/myservice/Debug.scala
 M src/test/scala/org/galaxio/performance/myservice/Stability.scala
?? src/test/scala/org/galaxio/performance/myservice/cases/OrderActions.scala
?? src/test/scala/org/galaxio/performance/myservice/feeders/
?? src/test/scala/org/galaxio/performance/myservice/scenarios/OrderScenario.scala
```

We open the new files and go through these questions:

- **Is everything else untouched?** `build.sbt`, `project/`, and `simulation.conf` are not in the list.
- **Does the test check the data?** The request that reads the order compares both the `sku` and the `quantity` with what was sent, and an order that was not found is a failure.
- **Is every order new?** The `id` is generated for each user.
- **Is each thing in its place?** Requests are in `cases`, data in `feeders`, the order of steps in `scenarios`, and only the load in the simulations.

If an answer is no, we start `claude --continue` and say what is wrong, the way we would in a review.

## 7. Run It Under Load

`Debug` sent one order. We run `Stability` ourselves, two users per second for twenty seconds:

```bash
docker run --rm --platform linux/amd64 --network perf-tests \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.8.0 \
  'umask 000 && sbt -batch -DbaseUrl=http://orders-api:8080 -DdbUrl=jdbc:postgresql://orders-db:5432/postgres -Dintensity="120 rpm" -DstageDuration="20 seconds" -DtestDuration="1 minute" "Gatling/testOnly org.galaxio.performance.myservice.Stability" && galaxio report gatling'
```

In the report we look for `0 failed`. Then the scenario is ours, and we commit it:

```bash
git add .
git commit -m "Save orders to PostgreSQL and check them"
```

## 8. Clean Up

```bash
docker rm -f orders-api orders-db
docker network rm perf-tests
```

## What We Have Now

We have a scenario written by an agent, checked by a run and by our own eyes. The same three steps work for the next task: say what to check and how to run it, let the agent work, and read the diff.

There is no finished code for this lesson, because each agent writes its own. To compare, see how we wrote such a scenario by hand in [Load-Test PostgreSQL with `gatling-jdbc-plugin`](jdbc.md). What else the plugin can do, such as reviewing a simulation, is in its [description](https://github.com/galax-io/ai-plugins/tree/main/plugins/galaxio-gatling).
