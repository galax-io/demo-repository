# Tutorial: Make Your Team's Own Template

Our team has a load test that works: `perf-tests`. The next service needs one too. We could copy the directory and correct the name and the address by hand, and do it again for every service after that. Instead, we will turn the project into a template of our team: one command then creates a project that has the right name and aims at the right service.

We continue where [Create a Project and Get Your First Report](first-report.md) ended: `galaxio` is installed, Docker is running, and we are in the directory `perf-tests`. We type every command in this same terminal.

The test runs in the Galaxio runtime image; [your own image](first-report.md#4-run-the-test) works as well.

## 1. Copy the Project into a Template

A *pack* is a directory with templates. Ours is `team-templates`, with one template, `load-test`. The directory `files` holds what a new project gets:

```bash
cd ..
mkdir -p team-templates/load-test/files/project
cp perf-tests/.gitignore perf-tests/.scalafmt.conf perf-tests/build.sbt team-templates/load-test/files/
cp perf-tests/project/*.scala perf-tests/project/*.sbt perf-tests/project/build.properties \
  team-templates/load-test/files/project/
cp -R perf-tests/src team-templates/load-test/files/
```

The two hidden files keep build output out of git and say how the code is formatted. `README.md` and `LICENSE` stay behind: they describe the first project. From `project` we take only our files: `sbt` wrote two directories of its own there while it built the project, and they are not part of a new one.

## 2. Mark What Differs Between Services

Two things change from service to service: the address and the name. We replace them with placeholders, which `galaxio` fills in for every new project:

```bash
sed -i.bak 's#^baseUrl = .*#baseUrl = "{{ .BaseUrl }}"#' team-templates/load-test/files/src/test/resources/simulation.conf
sed -i.bak 's#name := .*#name := "{{ .Name }}",#' team-templates/load-test/files/build.sbt
find team-templates -name '*.bak' -delete
grep -rn '{{' team-templates
```

Both placeholders are in place:

```text
team-templates/load-test/files/build.sbt:14:    name := "{{ .Name }}",
team-templates/load-test/files/src/test/resources/simulation.conf:2:baseUrl = "{{ .BaseUrl }}"
```

Everything else stays as it is: the simulations, the versions of the libraries, the settings of Gatling. That is what our team wants to have the same in every project.

## 3. Describe the Pack

`galaxio` learns about a pack from three small files.

The registry lists the packs. `local:team-templates` is a directory, counted from where we run `galaxio`. We create `team-templates/galaxio-registry.yaml`:

```yaml
apiVersion: galaxio.io/v1
kind: TemplateRegistry
packs:
  - name: team
    source: local:team-templates
    description: Load tests of our team
```

The pack lists its templates. We create `team-templates/galaxio-pack.yaml`:

```yaml
apiVersion: galaxio.io/v1
kind: TemplatePack
name: team
version: 0.1.0
description: Load tests of our team
templates:
  - name: load-test
    version: 0.1.0
    path: load-test
    description: A Gatling project aimed at our service
```

The template names its *inputs*, the values that fill the placeholders, and says where its files are. We create `team-templates/load-test/galaxio-template.yaml`:

```yaml
apiVersion: galaxio.io/v1
kind: Template
name: load-test
description: A Gatling project aimed at our service
engine: go-template
inputs:
  Name:
    type: string
    default: orders-api
  BaseUrl:
    type: string
    default: http://orders-api:8080
files:
  - from: files
    to: .
```

Let's check the pack:

```bash
galaxio template validate ./team-templates
```

```text
Template pack ./team-templates is valid
```

`validate` reads `galaxio-pack.yaml` and `galaxio-template.yaml`, not the registry and not the files we copied. `galaxio` reads every `{{` in the copied files as a placeholder, so a `{{` that a file of yours already has shows up only at `init`.

## 4. Create a Project for Another Service

Our next service is `billing-api`. We name the template as `pack/template` and give both inputs:

```bash
galaxio template init team/load-test --registry local:team-templates -d ./billing-tests --set Name=billing-api --set BaseUrl=http://billing-api:8080
cd billing-tests
grep -rn billing-api build.sbt src/test/resources/simulation.conf
```

```text
Rendered team/load-test to /home/you/billing-tests (16 files)
build.sbt:14:    name := "billing-api",
src/test/resources/simulation.conf:2:baseUrl = "http://billing-api:8080"
```

The new project already has its name and its address.

## 5. Run the New Project

We start a second `go-httpbin` as the billing service, and run `Debug` as in the first lesson:

```bash
docker network create billing-tests
docker run -d --name billing-api --network billing-tests mccutchen/go-httpbin:2.22.1
chmod -R a+rwX .
docker run --rm --network billing-tests \
  -v "$PWD":/home/nonroot/project -w /home/nonroot/project \
  galaxioteam/gatling-sbt-runtime:17-0.12.0 \
  'umask 000 && sbt -batch "Gatling/testOnly org.galaxio.performance.myservice.Debug"'
galaxio report gatling
```

```text
[info] Simulation Debug successful.
requests    1 (1 ok, 0 failed)
```

Notice that this time we did not pass `-DbaseUrl`: the project knows the address of its service.

## 6. Clean Up

We stop the service and remove its network:

```bash
docker rm -f billing-api
docker network rm billing-tests
```

```text
billing-api
billing-tests
```

## What We Have Now

`team-templates` is the template of our team: a load test for the next service is one `galaxio template init` away, and it starts from a project that we have seen run.

To give it to the team, put `team-templates` into a git repository and tag it. A colleague runs `git clone <url> team-templates`, then the same `galaxio template init` command from the directory that holds the clone.

`galaxio` can also read the pack from a public GitHub repository without a clone. Then `source` in `galaxio-registry.yaml` is `github:<owner>/<repo>#<tag>`, and a colleague passes `--registry github:<owner>/<repo>`: see [How to scaffold a load-test project from a template](https://github.com/galax-io/galaxio-cli/blob/main/docs/how-to/scaffold-and-manage-templates.md). All the fields of the three files are in the [templates reference](https://github.com/galax-io/galaxio-cli/blob/main/docs/reference/templates-and-configuration.md).

The three files are in [`examples/tutorials/own-template`](../../examples/tutorials/own-template): we can compare them with ours.
