# K8s Notes App

A full-stack, multi-tier **Notes CRUD** reference application built with **Spring Boot 4.2 (Java 25)**, **PostgreSQL 17**, and a containerized **Nginx + Vanilla JS Frontend**, designed for one-command deployment onto **Kubernetes**.

![Kubernetes Architecture](docs/architecture.png)

---

## Tech Stack

| Layer | Technology | Details |
| :--- | :--- | :--- |
| **Frontend** | HTML5, CSS3, Vanilla JS + **Nginx 1.27 Alpine** | Responsive CRUD UI (`K8s Notes Studio`), client-side search filter, live backend health badge, reverse proxy for `/api/*` & `/actuator/*` |
| **Backend API** | **Java 25** + **Spring Boot 4.2** + **Gradle 9** | Functional WebMVC HTTP routes, Spring Data JPA / Hibernate, RFC 7807 `ProblemDetail` errors, Spring Boot Actuator Kubernetes probes, graceful shutdown |
| **Database** | **PostgreSQL 17 Alpine** | Deployed as a Kubernetes `StatefulSet` with a `1Gi` `PersistentVolumeClaim` so data survives pod restarts |
| **Orchestration** | **Docker** + **Kubernetes** | Isolated `notes-system` namespace, `ConfigMap` & `Secret` injection, `initContainer` DB readiness gate, `LoadBalancer` / `NodePort` services |

---

## Project Structure

```text
k8s-notes-app/
├── docs/
│   └── architecture.png           # Multi-tier Kubernetes architecture diagram
├── frontend/
│   ├── Dockerfile                 # Nginx 1.27 Alpine image with envsubst upstream config
│   ├── default.conf.template      # Serves static UI + proxies /api/ and /actuator/ to backend
│   ├── index.html                 # Notes Studio single-page interface
│   ├── styles.css                 # Dark slate UI styling
│   └── app.js                     # Fetch-based CRUD logic, search filtering, health polling
├── k8s/
│   ├── 00-namespace.yaml          # Dedicated 'notes-system' namespace
│   ├── 01-config-and-secret.yaml  # DB host/port/name ConfigMap + DB user/password Secret
│   ├── 02-postgres.yaml           # PostgreSQL StatefulSet + 1Gi PVC + ClusterIP Service
│   ├── 03-notes-app.yaml          # Spring Boot Deployment (initContainer + probes) + Service
│   └── 04-frontend.yaml           # Frontend Nginx Deployment + LoadBalancer/NodePort Service
├── notes/
│   ├── Dockerfile                 # Multi-stage Java 25 build (eclipse-temurin:25-jdk -> 25-jre)
│   ├── build.gradle               # Spring Boot 4.2, Data JPA, WebMVC, Actuator, PostgreSQL
│   ├── compose.yaml               # Local Docker Compose PostgreSQL definition
│   └── src/                       # Application source code and unit / WebMvc slice tests
├── load-data.sh                   # Seeds sample notes into the running API
└── run.sh                         # Builds images, loads into cluster, deploys & verifies stack
```

---

## How Service Discovery & Configuration Work in Kubernetes

1. **Database DNS (`notes-postgres`)**: `k8s/02-postgres.yaml` creates a `ClusterIP` Service named `notes-postgres` on port `5432`. CoreDNS makes `notes-postgres` resolvable across the `notes-system` namespace.
2. **Externalized Config (`ConfigMap` & `Secret`)**: `k8s/01-config-and-secret.yaml` stores `DB_HOST=notes-postgres`, `DB_PORT=5432`, `DB_NAME=notesdb`, `DB_USER`, and `DB_PASSWORD`.
3. **Environment Injection**: Both `notes-postgres` and `notes-api` read from the same `ConfigMap` and `Secret`. Spring Boot resolves them in `application.yaml`:
   ```yaml
   url: ${SPRING_DATASOURCE_URL:jdbc:postgresql://${DB_HOST:localhost}:${DB_PORT:5432}/${DB_NAME:mydatabase}}
   ```
4. **Startup Ordering & Health Probes**:
   - `notes-api` runs a `wait-for-postgres` **init container** (`pg_isready`) before starting the JVM.
   - Kubernetes monitors `/actuator/health/liveness` and `/actuator/health/readiness` on `notes-api`, `/healthz` on `notes-frontend`, and `pg_isready` on `notes-postgres`.
5. **Same-Origin Reverse Proxy**: `notes-frontend` proxies `/api/*` and `/actuator/*` internally to `http://notes-api:8080`, eliminating browser CORS issues across environments.

---

## Prerequisites

- **Docker** (Docker Desktop, OrbStack, Colima, or Docker Engine)
- **kubectl** connected to a local Kubernetes cluster:
  - Docker Desktop Kubernetes, **Minikube**, **Kind**, or **k3d** (`run.sh` auto-detects and loads local images into Minikube/Kind/k3d automatically)
- *(Optional, for local IDE / Gradle runs outside Docker)*: **Java 25** (configured via [`mise.toml`](mise.toml))

---

## Quick Start — Run Everything on Kubernetes

From the repository root, run:

```bash
./run.sh
```

What `./run.sh` does:
1. Builds `k8s-notes-app:latest` (Spring Boot) and `k8s-notes-frontend:latest` (Nginx UI).
2. Loads both images into your active cluster (if using Minikube, Kind, or k3d).
3. Applies all manifests under `k8s/` in order and waits for PostgreSQL, Backend, and Frontend rollouts to report `Ready`.
4. Verifies `http://localhost:3000` (and automatically starts `kubectl port-forward` if your cluster does not bind `LoadBalancer` ports directly to `localhost`).

### Access the Application
- **Web UI**: [http://localhost:3000](http://localhost:3000)
- **Backend REST API (via Frontend Proxy)**: `http://localhost:3000/api/notes`
- **Backend REST API (Direct LoadBalancer / NodePort `30080`)**: `http://localhost:8080/api/notes`

### Seed Sample Data

```bash
./load-data.sh
```

### Inspect Status or Tear Down

```bash
# View pods, services, deployments, statefulsets, and PVCs
./run.sh status

# Delete the entire notes-system namespace and its resources
./run.sh down
```

---

## Local Hybrid Development (Backend in IntelliJ + Frontend in Docker)

When iterating on Java code with breakpoints in **IntelliJ IDEA**:

1. **Stop the Kubernetes stack** if ports `8080` or `3000` are occupied:
   ```bash
   ./run.sh down
   ```
2. **Start PostgreSQL locally** (skipped automatically if running via IntelliJ Ultimate's Spring Boot run config with working directory `notes/`, which auto-starts `notes/compose.yaml`):
   ```bash
   docker run --rm -d \
     --name notes-local-postgres \
     -e POSTGRES_DB=mydatabase \
     -e POSTGRES_USER=myuser \
     -e POSTGRES_PASSWORD=secret \
     -p 5432:5432 \
     postgres:17-alpine
   ```
3. **Run Backend in IntelliJ**:
   - Open `notes/` (ensure Project SDK & Gradle JVM are set to **Java 25**).
   - Run `com.k8s.notes.NotesApplication` (starts on `http://localhost:8080`).
4. **Run Frontend in Docker** pointing Nginx at your host machine:
   ```bash
   docker build -t k8s-notes-frontend:latest ./frontend

   docker run --rm -p 3000:8080 \
     -e BACKEND_URL=http://host.docker.internal:8080 \
     --name notes-frontend \
     k8s-notes-frontend:latest
   ```
5. Open [http://localhost:3000](http://localhost:3000).

---

## REST API Reference

Base path: `/api/notes`

| Method | Endpoint | Status | Description |
| :--- | :--- | :--- | :--- |
| `GET` | `/api/notes` | `200 OK` | List all notes ordered by `updatedAt` descending |
| `GET` | `/api/notes/{id}` | `200 OK` / `404` | Retrieve a single note by ID |
| `POST` | `/api/notes` | `201 Created` | Create a new note (`title` required, non-blank) |
| `PUT` | `/api/notes/{id}` | `200 OK` / `404` | Update an existing note's `title` and `content` |
| `DELETE` | `/api/notes/{id}` | `204 No Content` / `404` | Delete a note by ID |

### Example `curl` Requests

```bash
# Create a note
curl -i -X POST http://localhost:3000/api/notes \
  -H "Content-Type: application/json" \
  -d '{"title":"Deploy to Kubernetes","content":"Verify PVC and readiness probes"}'

# List all notes
curl -s http://localhost:3000/api/notes

# Update note #1
curl -i -X PUT http://localhost:3000/api/notes/1 \
  -H "Content-Type: application/json" \
  -d '{"title":"Deploy to Kubernetes (Done)","content":"All pods running in notes-system"}'

# Delete note #1
curl -i -X DELETE http://localhost:3000/api/notes/1
```

### Sample JSON Response

```json
{
  "id": 1,
  "title": "Deploy to Kubernetes",
  "content": "Verify PVC and readiness probes",
  "createdAt": "2026-12-17T18:00:00Z",
  "updatedAt": "2026-12-17T18:00:00Z"
}
```

### Health & Probe Endpoints

- `GET /actuator/health` — Overall Spring Boot + PostgreSQL health status
- `GET /actuator/health/liveness` — Kubernetes liveness probe
- `GET /actuator/health/readiness` — Kubernetes readiness probe
- `GET /healthz` — Nginx frontend container health check

---

## Running Tests

Run the unit and `@WebMvcTest` HTTP endpoint tests (no running PostgreSQL instance required):

```bash
cd notes
./gradlew test
```
