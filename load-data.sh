#!/usr/bin/env bash
set -euo pipefail

# Seeds sample notes into the k8s-notes Spring Boot API (/api/notes).
# Usage:
#   ./load-data.sh [BASE_URL]
# Environment overrides:
#   NOTES_API_URL   Base URL of the Notes app (e.g., http://localhost:8080)
#   K8S_NAMESPACE   Optional Kubernetes namespace to search for a notes Service

BASE_URL="${1:-${NOTES_API_URL:-}}"
PF_PID=""

cleanup() {
  if [[ -n "${PF_PID}" ]] && kill -0 "${PF_PID}" 2>/dev/null; then
    kill "${PF_PID}" 2>/dev/null || true
    wait "${PF_PID}" 2>/dev/null || true
  fi
}
trap cleanup EXIT

probe_health() {
  local url="$1"
  curl -fsS --max-time 2 "${url}/actuator/health" >/dev/null 2>&1
}

resolve_base_url() {
  if [[ -n "${BASE_URL}" ]]; then
    BASE_URL="${BASE_URL%/}"
    return
  fi

  for candidate in "http://localhost:8080" "http://localhost:30080"; do
    if probe_health "${candidate}"; then
      BASE_URL="${candidate}"
      return
    fi
  done

  if command -v kubectl >/dev/null 2>&1; then
    local namespaces=()
    if [[ -n "${K8S_NAMESPACE:-}" ]]; then
      namespaces+=("${K8S_NAMESPACE}")
    else
      namespaces+=("notes-system" "notes" "notes-app" "k8s-notes" "default")
    fi

    for ns in "${namespaces[@]}"; do
      local svc
      svc="$(kubectl get svc -n "${ns}" -o jsonpath='{range .items[*]}{.metadata.name}{"\n"}{end}' 2>/dev/null \
        | grep -E '^(notes-api|notes|notes-app|notes-service|k8s-notes)$' | head -n 1 || true)"
      if [[ -n "${svc}" ]]; then
        local svc_port
        svc_port="$(kubectl get svc "${svc}" -n "${ns}" -o jsonpath='{.spec.ports[0].port}' 2>/dev/null || echo "8080")"
        local local_port=18080
        echo "Starting temporary port-forward to svc/${svc} in namespace '${ns}' on localhost:${local_port}..."
        kubectl port-forward -n "${ns}" "svc/${svc}" "${local_port}:${svc_port}" >/dev/null 2>&1 &
        PF_PID=$!
        BASE_URL="http://localhost:${local_port}"
        return
      fi
    done
  fi

  BASE_URL="http://localhost:8080"
}

wait_for_api() {
  echo "Checking Notes API readiness at ${BASE_URL}..."
  for _ in {1..15}; do
    if probe_health "${BASE_URL}"; then
      return 0
    fi
    sleep 1
  done
  echo "Error: Notes API is not reachable at ${BASE_URL}." >&2
  echo "Start the stack first or pass a custom URL: ./load-data.sh http://localhost:8080" >&2
  exit 1
}

post_note() {
  local title="$1"
  local content="$2"
  local payload
  payload="$(printf '{"title":"%s","content":"%s"}' "${title}" "${content}")"

  local response
  response="$(curl -fsS -X POST "${BASE_URL}/api/notes" \
    -H "Content-Type: application/json" \
    -d "${payload}")"
  echo "  + Created: ${response}"
}

resolve_base_url
wait_for_api

echo "Loading sample notes into ${BASE_URL}/api/notes..."

post_note "Cluster Rollout Checklist" "Verify Postgres PVC binding, ConfigMap keys, and readiness probes on /actuator/health/readiness."
post_note "Database Backup Plan" "Schedule nightly pg_dump jobs against mydatabase and store snapshots in object storage."
post_note "API Smoke Test Commands" "Run GET, POST, PUT, and DELETE against /api/notes to confirm JPA persistence across pod restarts."
post_note "Java 25 Runtime Notes" "Spring Boot 4.2 service compiled with Java 25 toolchain and packaged with graceful shutdown enabled."
post_note "Observability Follow-up" "Expose actuator health probes for liveness and readiness checks inside the Kubernetes Deployment."

echo ""
echo "Current notes stored in PostgreSQL (${BASE_URL}/api/notes):"
curl -fsS "${BASE_URL}/api/notes"
echo ""
