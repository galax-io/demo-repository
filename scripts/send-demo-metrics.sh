#!/usr/bin/env bash

set -euo pipefail

host="${GRAPHITE_HOST:-127.0.0.1}"
port="${GRAPHITE_PORT:-2003}"
transport="${GRAPHITE_TRANSPORT:-tcp}"
series_count="${SERIES_COUNT:-30}"
spacing_seconds="${SPACING_SECONDS:-60}"
base_timestamp="$(date +%s)"

emit_metric() {
  local timestamp="$1"
  local requests="$2"
  local errors="$3"
  local latency="$4"

  cat <<EOF
demo.local.app-1.requests.value ${requests} ${timestamp}
demo.local.app-1.errors.value ${errors} ${timestamp}
demo.local.app-1.latency.value ${latency} ${timestamp}
EOF
}

payload_file="$(mktemp)"
trap 'rm -f "${payload_file}"' EXIT

for ((i = series_count - 1; i >= 0; i--)); do
  timestamp="$((base_timestamp - (i * spacing_seconds)))"
  requests="$((120 + (series_count - i) * 3))"
  errors="$(((series_count - i) % 4))"
  latency="$((180 + ((series_count - i) % 7) * 12))"
  emit_metric "${timestamp}" "${requests}" "${errors}" "${latency}" >> "${payload_file}"
done

if [[ "${transport}" == "udp" ]]; then
  nc -u -w 1 "${host}" "${port}" < "${payload_file}"
else
  nc -w 1 "${host}" "${port}" < "${payload_file}"
fi

echo "Sent demo metrics to ${transport}://${host}:${port}"
