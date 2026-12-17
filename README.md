# K8s Notes App

A multi-tier Notes CRUD web application built with **Spring Boot 4.2 (Java 25)**, **PostgreSQL 17**, and an **Nginx-backed Frontend UI**, packaged with Docker and deployed on **Kubernetes**.

![Kubernetes Architecture](docs/architecture.png)

## Architecture Overview

All workloads run inside the isolated `notes-system` Kubernetes namespace:

1. **Tier 1 — Frontend (`notes-frontend`)**
   - **Nginx 1.27 Alpine** container serving the Notes Studio single-page UI (`frontend/`) and reverse-proxying `/api/*` and `/actuator/*` to `http://notes-api:8080` via internal cluster DNS.
   - Exposed via a `LoadBalancer` Service on port `3000` (`NodePort: 30030`).
2. **Tier 2 — Backend API (`notes-api`)**
   - **Spring Boot 4.2 + Java 25** REST service (`notes/`) using Spring Data JPA and Actuator liveness/readiness probes.
   - Includes a `wait-for-postgres` init container and exposes port `8080` (`NodePort: 30080`).
3. **Tier 3 — Database (`notes-postgres`)**
   - **PostgreSQL 17 Alpine** `StatefulSet` backed by a `1Gi` `PersistentVolumeClaim` (`postgres-storage`) and an internal `ClusterIP` Service on port `5432`.
4. **Shared Configuration**
   - `ConfigMap` (`notes-db-config`) and `Secret` (`notes-db-credentials`) supply database host, port, name, username, and password to both the backend and PostgreSQL pods.

## Quick Start (Kubernetes)

Build both container images, load them into your active Kubernetes cluster (Docker Desktop, Minikube, Kind, or k3d), and deploy all manifests at once:

```bash
./run.sh
```

- **Web UI**: `http://localhost:3000`
- **REST API**: `http://localhost:8080/api/notes` (or via proxy at `http://localhost:3000/api/notes`)

Seed sample notes into PostgreSQL:

```bash
./load-data.sh
```

Check status or tear down the stack:

```bash
./run.sh status
./run.sh down
```

## REST Endpoints

| Method   | Path              | Description              |
| -------- | ----------------- | ------------------------ |
| `GET`    | `/api/notes`      | List all notes           |
| `GET`    | `/api/notes/{id}` | Get a single note by ID  |
| `POST`   | `/api/notes`      | Create a new note        |
| `PUT`    | `/api/notes/{id}` | Update an existing note  |
| `DELETE` | `/api/notes/{id}` | Delete a note            |
