#!/usr/bin/env bash
# The canary: every simulation, for every `-Dprotocols` value, inside the Galaxio runtime image, with
# each simulation.log decoded by the `galaxio report gatling` that ships in that image.
# `galaxio report gatling` gives numbers, not a verdict: `report` below turns them into one, because a
# simulation without assertions exits with 0 even when requests fail.
#
#   canary.sh protocols        the protocols the canary covers, as a JSON list
#   canary.sh run <protocol>   start the stand, run every simulation in the `runner` service, stop it
#   canary.sh verdict <protocol>   say how each simulation of the protocol ended, fail when one is not ok
#   canary.sh report <dir>     verdict, Markdown summary and <dir>/metrics.prom from the results
#   canary.sh push <file>      send metrics.prom to CANARY_METRICS_URL with CANARY_METRICS_TOKEN
set -uo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 2

readonly package=org.galaxio.performance.demo.showcase
readonly sources=src/test/scala/org/galaxio/performance/demo/showcase
readonly results=target/canary
readonly deps=target/deps
readonly sbt2=schema-registry-sbt2
readonly series_limit=1000

protocols() {
  sed -n 's/.*val allowedNames.*= Seq(\(.*\))$/\1/p' "$sources/showcase.scala" |
    grep -o '"[^"]*"' | tr -d '"' | grep -vx all
}

# MixedLoad does not read -Dprotocols, so it runs only with http. It runs twice: its returning customers
# come from the sessions the first run saved.
readonly second_run=MixedLoad-second-run
readonly returning_request="GET /bearer with a saved token"

simulations() {
  grep -l 'extends Simulation' "$sources"/*.scala | sed 's|.*/||; s|\.scala$||' |
    if [ "$1" = http ]; then cat && echo "$second_run"; else grep -vx MixedLoad; fi
}

profile_of() {
  case $1 in
    http) echo picatinny ;;
    kafka-avro) echo kafka ;;
    *) echo "$1" ;;
  esac
}

run() {
  local protocol=$1 profile
  protocols | grep -qx -- "$protocol" || {
    echo "unknown protocol: $protocol" >&2
    return 2
  }
  profile=$(profile_of "$protocol")
  rm -rf "${results:?}/$protocol"
  trap 'docker compose --profile all down -v >/dev/null 2>&1' EXIT
  docker compose --profile "$profile" up -d --wait --wait-timeout 180 || return 1
  docker compose run --rm runner "umask 000 && bash scripts/canary.sh in-runtime $protocol"
}

# sbt reads its downloads from the workspace, seeded with what the image ships, so that CI can carry
# them between runs: package repositories answer HTTP 429 to repeated downloads from shared runners.
reuse_downloads() {
  local cache=$PWD/$deps
  mkdir -p "$cache/coursier" "$cache/boot"
  cp -an "$HOME/.cache/coursier/." "$cache/coursier/" 2>/dev/null
  cp -an "$HOME/.sbt/boot/." "$cache/boot/" 2>/dev/null
  export COURSIER_CACHE=$cache/coursier/v1
  export SBT_OPTS="${SBT_OPTS:-} -Dsbt.boot.directory=$cache/boot -Dcoursier.cache=$cache/coursier/v1"
}

# resolve <directory> <task>: fetch what the build in <directory> needs, trying again after a refused download
resolve() {
  local pause
  for pause in 60 120 0; do
    (cd "$1" && sbt -batch "$2") && return 0
    [ "$pause" -eq 0 ] || sleep "$pause"
  done
  return 1
}

# one_x_candidate: whether the run checks a candidate build of a library or of the 1.x plugin
one_x_candidate() {
  [ -e candidate.sbt ] || [ -e project/candidate.sbt ]
}

# same_schemas: every schema that 1.x downloaded is, byte for byte, what 2.x downloaded
same_schemas() {
  local file
  for file in target/schemas-1x/*.avsc; do
    cmp "$file" "target/schemas/${file##*/}" || return 1
  done
}

# schema <sbt argument>...: register the schema of the stand and download it into target/schemas, which the simulations
# read. sbt-schema-registry-plugin 2.x runs on sbt 2 alone and only downloads, so 1.x registers. The released 1.x
# downloads too, and schema-registry-sbt2/ has to download the same files. A candidate build is checked without the
# released 2.x: a 2.x one (schema-registry-sbt2/project/candidate.sbt) downloads by itself, and after the download of a
# library or 1.x build 2.x does not run at all.
schema() {
  rm -rf target/schemas target/schemas-1x || return 1
  if [ -e "$sbt2/project/candidate.sbt" ]; then
    sbt -batch "$@" "Compile / schemaRegistryRegister" || return 1
  else
    sbt -batch "$@" "Compile / schemaRegistryRegister" "Compile / schemaRegistryDownload" || return 1
    ! one_x_candidate || return 0
    mv target/schemas target/schemas-1x || return 1
  fi
  (cd "$sbt2" && sbt -batch -DschemaRegistryUrl=http://schema-registry:8081 schemaRegistryDownload) || return 1
  [ ! -d target/schemas-1x ] || same_schemas
}

in_runtime() {
  local protocol=$1 simulation out before created started sim_exit report_exit
  local -a targets=(
    -Dprotocols="$protocol"
    -DbaseUrl=http://httpbin:8080
    -DdbUrl=jdbc:postgresql://postgres:5432/postgres
    -DkafkaUrl=kafka:19092
    -DschemaRegistryUrl=http://schema-registry:8081
    -DamqpHost=rabbitmq
    -DpicatinnyStand=true
    -DsessionStore=redis
    -DredisHost=redis
    -DinvoiceUrl=https://wiremock:8443
    -DvaultUrl=http://wiremock:8080
  )
  reuse_downloads
  resolve . Test/update || return 1
  if [ "$protocol" = kafka-avro ]; then
    one_x_candidate || resolve "$sbt2" update || return 1
    schema "${targets[@]}" || return 1
  fi
  mkdir -p target/gatling
  for simulation in $(simulations "$protocol"); do
    out=$results/$protocol/$simulation
    rm -rf "$out"
    mkdir -p "$out"
    before=$(ls target/gatling)
    sbt -batch "${targets[@]}" "Gatling/testOnly $package.${simulation%-second-run}"
    sim_exit=$?
    created=$(comm -13 <(echo "$before" | sort) <(ls target/gatling | sort))
    started=false
    report_exit=1
    if [ -n "$created" ] && [ "$(echo "$created" | wc -l)" -eq 1 ]; then
      started=true
      rm -f "target/gatling/$created/js/stats.json"
      galaxio report gatling "target/gatling/$created" -o stats
      report_exit=$?
      [ "$report_exit" -eq 0 ] && cp "target/gatling/$created/js/stats.json" "$out/stats.json"
    fi
    printf '{"started":%s,"sim_exit":%d,"report_exit":%d}\n' "$started" "$sim_exit" "$report_exit" >"$out/result.json"
  done
}

readonly nodes='def nodes: ., (.contents // {} | .[] | nodes);
  def rows: nodes | select(.type == "REQUEST" or (.path // "") == "")
    | {request: (if (.path // "") == "" then "All Requests" else .path end), s: .stats};'

status_of() {
  local out=$1
  [ -f "$out/result.json" ] || {
    echo missing
    return
  }
  jq -r --slurpfile stats <(cat "$out/stats.json" 2>/dev/null) \
    --arg returning "$([ "${out##*/}" = "$second_run" ] && echo "$returning_request")" "$nodes"'
    if .started | not then "not-started"
    elif .report_exit != 0 or ($stats | length) == 0 then "unreadable"
    elif $stats[0].stats.numberOfRequests.total == 0 then "no-requests"
    elif $returning != "" and ([$stats[0] | rows | .request] | index($returning) | not) then "no-returning-customers"
    elif $stats[0].stats.numberOfRequests.ko > 0 then "failed-requests"
    elif .sim_exit != 0 then "sim-failed"
    else "ok" end' "$out/result.json"
}

verdict() {
  local protocol=$1 simulation out status failed=0
  for simulation in $(simulations "$protocol"); do
    out=$results/$protocol/$simulation
    status=$(status_of "$out")
    echo "$protocol $simulation: $status"
    [ "$status" = ok ] && continue
    failed=1
    [ "$status" = failed-requests ] &&
      jq -r "$nodes"' rows | select(.s.numberOfRequests.ko > 0) | "  failed \(.s.numberOfRequests.ko) of \(.s.numberOfRequests.total): \(.request)"' "$out/stats.json"
  done
  return "$failed"
}

series() {
  jq -r --arg simulation "$1" --arg protocol "$2" "$nodes"'
    def escaped: gsub("\\\\"; "\\\\") | gsub("\""; "\\\"") | gsub("\n"; "\\n");
    rows | .s as $s | (.request | escaped) as $request
    | [
        ["galaxio_canary_requests", "count", $s.numberOfRequests.total],
        ["galaxio_canary_requests", "failed", $s.numberOfRequests.ko],
        ["galaxio_canary_requests_per_second", "rps", $s.meanNumberOfRequestsPerSecond.total],
        ["galaxio_canary_response_time_milliseconds", "min", $s.minResponseTime.total],
        ["galaxio_canary_response_time_milliseconds", "mean", $s.meanResponseTime.total],
        ["galaxio_canary_response_time_milliseconds", "max", $s.maxResponseTime.total],
        ["galaxio_canary_response_time_milliseconds", "p50", $s.percentiles1.total],
        ["galaxio_canary_response_time_milliseconds", "p75", $s.percentiles2.total],
        ["galaxio_canary_response_time_milliseconds", "p95", $s.percentiles3.total],
        ["galaxio_canary_response_time_milliseconds", "p99", $s.percentiles4.total]
      ][]
    | select(.[2] | type == "number")
    | "\(.[0]){simulation=\"\($simulation)\",protocol=\"\($protocol)\",request=\"\($request)\",stat=\"\(.[1])\"} \(.[2])"
  ' "$3"
}

table() {
  jq -r --arg simulation "$1" --arg protocol "$2" --arg status "$3" "$nodes"'
    rows | .s as $s
    | "| \($protocol) | \($simulation) | \(.request | gsub("\\|"; "\\|")) | \($s.numberOfRequests.total) | \($s.numberOfRequests.ko) | \($s.meanNumberOfRequestsPerSecond.total * 100 | round / 100) | \($s.percentiles1.total) | \($s.percentiles3.total) | \($s.percentiles4.total) | \($status) |"
  ' "$4"
}

report() {
  local dir=$1 protocol simulation out status verdict=0 summary image
  mkdir -p "$dir"
  : >"$dir/metrics.prom"
  summary=$(mktemp)
  image=$(sed -n 's/^ *image: *\(galaxioteam\/gatling-sbt-runtime:.*\)$/\1/p' docker-compose.yml)
  {
    echo "## Canary"
    echo
    echo "Runtime image: \`$image\`"
    echo
    echo "| Protocol | Simulation | Request | Requests | Failed | RPS | p50 ms | p95 ms | p99 ms | Simulation verdict |"
    echo "| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |"
  } >"$summary"
  for protocol in $(protocols); do
    for simulation in $(simulations "$protocol"); do
      out=$dir/$protocol/$simulation
      status=$(status_of "$out")
      [ "$status" = ok ] || verdict=1
      case $status in
        missing | not-started | unreadable)
          echo "| $protocol | $simulation | - | - | - | - | - | - | - | $status |" >>"$summary"
          ;;
        *)
          table "$simulation" "$protocol" "$status" "$out/stats.json" >>"$summary"
          series "$simulation" "$protocol" "$out/stats.json" >>"$dir/metrics.prom"
          ;;
      esac
    done
  done
  printf '\nChain check: **%s**\n' "$([ "$verdict" -eq 0 ] && echo passed || echo failed)" >>"$summary"
  cat "$summary" >>"${GITHUB_STEP_SUMMARY:-/dev/stdout}"
  rm -f "$summary"
  return "$verdict"
}

delivery() {
  echo "Delivery: **$1**" | tee -a "${GITHUB_STEP_SUMMARY:-/dev/null}"
}

push() {
  local file=$1 url=${CANARY_METRICS_URL:-} token=${CANARY_METRICS_TOKEN:-} count body code
  if [ -z "$url" ] && [ -z "$token" ]; then
    delivery "skipped, no secrets are set"
    return 0
  fi
  [ -n "$url" ] || {
    delivery "misconfigured, CANARY_METRICS_URL is not set"
    return 1
  }
  [ -n "$token" ] || {
    delivery "misconfigured, CANARY_METRICS_TOKEN is not set"
    return 1
  }
  [[ $url == https://* ]] || {
    delivery "misconfigured, CANARY_METRICS_URL is not an https:// address"
    return 1
  }
  count=$(grep -c . "$file" 2>/dev/null)
  [ "${count:-0}" -gt 0 ] || {
    delivery "failed, there are no metrics to send"
    return 1
  }
  [ "$count" -le "$series_limit" ] || {
    delivery "refused, $count series exceed the limit of $series_limit"
    return 1
  }
  body=$(mktemp)
  sed "s/\$/ $(($(date +%s) * 1000))/" "$file" >"$body"
  code=$(
    curl --config - --silent --output /dev/null --write-out '%{http_code}' --proto '=https' \
      --connect-timeout 10 --max-time 30 --retry 3 --retry-all-errors --retry-max-time 85 2>/dev/null <<CONFIG
url = "$url"
header = "Authorization: Bearer $token"
header = "Content-Type: text/plain"
data-binary = "@$body"
CONFIG
  )
  rm -f "$body"
  case $code in
    2??) delivery "sent $count series, HTTP $code" ;;
    *)
      delivery "failed, HTTP ${code:-000}"
      return 1
      ;;
  esac
}

case ${1:-} in
  protocols)
    protocols | jq -Rcn '[inputs]'
    ;;
  run) run "${2:?protocol}" ;;
  in-runtime) in_runtime "${2:?protocol}" ;;
  verdict) verdict "${2:?protocol}" ;;
  report) report "${2:?directory}" ;;
  push) push "${2:?metrics file}" ;;
  *)
    sed -n '/^#   /p' "${BASH_SOURCE[0]}" >&2
    exit 2
    ;;
esac
