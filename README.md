# UNITECH Child Part Traceability Management System

End-to-end microservices platform and React web application for manufacturing component traceability from SAP BOM upload and Store inventory through Production QR scanning, QA inspection, and Main QR genealogy PDF reporting.

## Architecture & Ports

| Service | Port | Database | Responsibility |
| --- | --- | --- | --- |
| `service-registry` | 8761 | - | Eureka service discovery |
| `api-gateway` | 8080 | - | Routing, CORS, correlation IDs, JWT validation |
| `auth-service` | 8081 | `auth_db` | Users, roles, JWT issuance, auth audit trail |
| `master-data-service` | 8082 | `master_data_db` | Products, Components, Suppliers, SAP BOM Excel upload, unique component QRs |
| `store-service` | 8083 | `store_db` | Material receipts, atomic stock balance, order issues, reversals, adjustments |
| `production-service` | 8084 | `production_db` | Production orders, BOM snapshot, Option B QR scan validation, completion gate |
| `qa-service` | 8085 | `qa_db` | QA inspection checklists, non-conformances, reinspection history |
| `traceability-service` | 8086 | `traceability_db` | QA-gated final product UID, Main QR, genealogy aggregation, PDF/Excel reports |
| `frontend` | 5173 | - | React + Vite operational UI for all roles & Section 10 reports |

## Environment Configuration

1. Copy `.env.example` to `.env` and set `DB_USERNAME`, `DB_PASSWORD`, `APP_JWT_SECRET`, and `APP_JWT_ISSUER`.
2. Ensure MySQL 8.0.x is running and run `docs/sql/01_create_databases.sql` if databases are not yet created.

## Build & Run

```powershell
# 1. Build all 8 microservices and frontend
.\build-all.ps1

# 2. Start all services in dependency order
.\start-all.ps1

# 3. Stop all services
.\stop-all.ps1
```

## Default Dev Accounts (Seeded if Missing)

- `sysadmin` / `Admin@12345` (`MASTER_ADMIN`, or `admin` if freshly seeded)
- `mgr1` / `Manager@123` (`MANAGER`)
- `store1` / `Store@12345` (`STORE`)
- `op1` / `Operator@123` (`OPERATOR`)
- `qa1` / `Qa@12345` (`QA`)
