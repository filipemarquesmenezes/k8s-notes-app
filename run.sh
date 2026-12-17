#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
APP_DIR="${ROOT_DIR}/notes"
FRONTEND_DIR="${ROOT_DIR}/frontend"
K8S_DIR="${ROOT_DIR}/k8s"
NAMESPACE="notes-system"
API_IMAGE="k8s-notes-app:latest"
FRONTEND_IMAGE="k8s-notes-frontend:latest"
FRONTEND_PORT="${FRONTEND_PORT:-3000}"
API_PORT="${API_PORT:-8080}"

ACTION="${1:-up}"

require_cmd() {
  if ! command -v "$1" >/dev/null 2>&1; then
    echo "Error: required command '$1' is not installed or not in PATH." >&2
    exit 1
  fi
}

load_image_into_cluster() {
  local image_tag="$1"
  local ctx
  ctx="$(kubectl config current-context 2>/dev/null || true)"

  if [[ "${ctx}" == minikube* ]] && command -v minikube >/dev/null 2>&1; then
    echo "==> Loading ${image_tag} into Minikube (${ctx})..."
    minikube image load "${image_tag}"
  elif [[ "${ctx}" == kind-* ]] && command -v kind >/dev/null 2>&1; then
    local cluster_name="${ctx#kind-}"
    echo "==> Loading ${image_tag} into Kind cluster '${cluster_name}'..."
    kind load docker-image "${image_tag}" --name "${cluster_name}"
  elif [[ "${ctx}" == k3d-* ]] && command -v k3d >/dev/null 2>&1; then
    local cluster_name="${ctx#k3d-}"
    echo "==> Importing ${image_tag} into k3d cluster '${cluster_name}'..."
    k3d image import "${image_tag}" -c "${cluster_name}"
  fi
}

deploy_all() {
  require_cmd docker
  require_cmd kubectl

  echo "==> Checking Kubernetes cluster connectivity..."
  if ! kubectl cluster-info >/dev/null 2>&1; then
    echo "Error: kubectl cannot reach a Kubernetes cluster. Start Docker Desktop Kubernetes (or Minikube/Kind) and retry." >&2
    exit 1
  fi

  echo "==> Building backend Docker image ${API_IMAGE}..."
  docker build -t "${API_IMAGE}" "${APP_DIR}"

  echo "==> Building frontend Docker image ${FRONTEND_IMAGE}..."
  docker build -t "${FRONTEND_IMAGE}" "${FRONTEND_DIR}"

  load_image_into_cluster "${API_IMAGE}"
  load_image_into_cluster "${FRONTEND_IMAGE}"

  local api_existed="false"
  local frontend_existed="false"
  if kubectl get deployment notes-api -n "${NAMESPACE}" >/dev/null 2>&1; then
    api_existed="true"
  fi
  if kubectl get deployment notes-frontend -n "${NAMESPACE}" >/dev/null 2>&1; then
    frontend_existed="true"
  fi

  echo "==> Applying Kubernetes manifests from ${K8S_DIR}..."
  kubectl apply -f "${K8S_DIR}/00-namespace.yaml"
  kubectl apply -f "${K8S_DIR}/01-config-and-secret.yaml"
  kubectl apply -f "${K8S_DIR}/02-postgres.yaml"
  kubectl apply -f "${K8S_DIR}/03-notes-app.yaml"
  kubectl apply -f "${K8S_DIR}/04-frontend.yaml"

  echo "==> Waiting for PostgreSQL StatefulSet to become ready..."
  kubectl rollout status statefulset/notes-postgres -n "${NAMESPACE}" --timeout=180s

  if [[ "${api_existed}" == "true" ]]; then
    echo "==> Restarting notes-api Deployment to pick up rebuilt image..."
    kubectl rollout restart deployment/notes-api -n "${NAMESPACE}"
  fi
  echo "==> Waiting for notes-api Deployment to become ready..."
  kubectl rollout status deployment/notes-api -n "${NAMESPACE}" --timeout=180s

  if [[ "${frontend_existed}" == "true" ]]; then
    echo "==> Restarting notes-frontend Deployment to pick up rebuilt image..."
    kubectl rollout restart deployment/notes-frontend -n "${NAMESPACE}"
  fi
  echo "==> Waiting for notes-frontend Deployment to become ready..."
  kubectl rollout status deployment/notes-frontend -n "${NAMESPACE}" --timeout=120s

  echo ""
  echo "==> Cluster resources in namespace '${NAMESPACE}':"
  kubectl get pods,svc,pvc -n "${NAMESPACE}"

  echo ""
  if command -v curl >/dev/null 2>&1 && curl -fsS "http://localhost:${FRONTEND_PORT}/healthz" >/dev/null 2>&1; then
    echo "==> Frontend UI is live at: http://localhost:${FRONTEND_PORT}"
    echo "==> Backend API is live at: http://localhost:${API_PORT}/api/notes (and proxied via http://localhost:${FRONTEND_PORT}/api/notes)"
    print_examples "${FRONTEND_PORT}"
  else
    echo "==> LoadBalancer is not directly bound on localhost:${FRONTEND_PORT}; starting kubectl port-forward (Ctrl+C to stop)..."
    echo "==> Open Frontend UI at: http://localhost:${FRONTEND_PORT}"
    print_examples "${FRONTEND_PORT}"
    kubectl port-forward -n "${NAMESPACE}" svc/notes-frontend "${FRONTEND_PORT}:3000"
  fi
}

print_examples() {
  local port="$1"
  cat <<EOF

Sample CRUD requests (via frontend reverse proxy on port ${port}):
  # Create a note
  curl -i -X POST http://localhost:${port}/api/notes \\
    -H "Content-Type: application/json" \\
    -d '{"title":"First K8s Note","content":"Stored in PostgreSQL on Kubernetes"}'

  # List all notes
  curl -s http://localhost:${port}/api/notes

  # Update note by ID
  curl -i -X PUT http://localhost:${port}/api/notes/1 \\
    -H "Content-Type: application/json" \\
    -d '{"title":"Updated K8s Note","content":"Updated content"}'

  # Delete note by ID
  curl -i -X DELETE http://localhost:${port}/api/notes/1

Tear down everything:
  ./run.sh down
EOF
}

case "${ACTION}" in
  up|start|run)
    deploy_all
    ;;
  down|clean|delete)
    require_cmd kubectl
    echo "==> Deleting namespace '${NAMESPACE}' and all its resources..."
    kubectl delete namespace "${NAMESPACE}" --ignore-not-found
    ;;
  status)
    require_cmd kubectl
    kubectl get all,pvc -n "${NAMESPACE}"
    ;;
  *)
    echo "Usage: $0 [up|down|status]" >&2
    exit 1
    ;;
esac
