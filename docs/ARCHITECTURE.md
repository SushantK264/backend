# UNI-TECH Child Part Traceability Management System — Architecture & Design Specification

## 1. System Overview & Microservices Topology
| Service | Port | Database (`MySQL 8.0`) | Responsibilities |
|---|---|---|---|
| `service-registry` | `8761` | — | Eureka Service Discovery |
| `api-gateway` | `8080` | — | Edge routing, JWT signature/expiry verification, CORS, correlation IDs |
| `auth-service` | `8081` | `auth_db` | Authentication (`JWT`), RBAC roles (`ADMIN`, `USER`) & departments (`PRODUCTION`, `STORE`, `QUALITY`, `ALL`), user management |
| `master-data-service` | `8082` | `master_data_db` | `.xlsx` BOM validation, atomic serialized child-part QR sequences (`CP001-0001`), sticker print/reprint history, thermal printer configuration |
| `store-service` | `8083` | `store_db` | Material requests from Production, QR sticker verification, picking checklists, issue handover to Production |
| `production-service` | `8084` | `production_db` | Auto Request creation (`REQ-...`), dynamic stations, station-wise child-part allocation, transactional QR/manual consumption, station completion |
| `qa-service` | `8085` | `qa_db` | Per-child-part inspection checklist, defect/rejection capture (`NonConformance`), approval gate, rework trigger |
| `traceability-service` | `8086` | `traceability_db` | Final Product Serial Number (`SN-...`) & secure Final QR (`UT-FP-...`), immutable genealogy ledger, Delivery Management, After-Sales Child Part Replacements, Unified Enterprise Audit Trail, PDF/Excel reports |
| `frontend` | `5173` | — | React 19 + TypeScript + Vite SPA |

---

## 2. Entity Relationship Architecture

```mermaid
erDiagram
    BOM ||--o{ BOM_ITEM : "contains serialized"
    COMPONENT_SEQUENCE ||--o{ BOM_ITEM : "generates unique UID"
    BOM ||--o{ STICKER_PRINT_HISTORY : "tracks print/reprint"
    BOM ||--|| PRODUCTION_ORDER : "auto creates REQ"
    PRODUCTION_ORDER ||--o{ PRODUCTION_ORDER_LINE : "tracks allocation & usage"
    PRODUCTION_ORDER ||--o{ ORDER_STATION_STATUS : "tracks station completion"
    PRODUCTION_ORDER ||--|| STORE_MATERIAL_REQUEST : "sends to Store"
    STORE_MATERIAL_REQUEST ||--o{ STORE_MATERIAL_REQUEST_ITEM : "checklist & QR verify"
    PRODUCTION_ORDER ||--o{ QA_INSPECTION : "quality attempts"
    QA_INSPECTION ||--o{ QA_INSPECTION_ITEM : "per child-part verdict"
    QA_INSPECTION ||--o{ NON_CONFORMANCE : "on rejection"
    PRODUCTION_ORDER ||--|| FINISHED_PRODUCT : "approved release"
    FINISHED_PRODUCT ||--o{ GENEALOGY_LINK : "immutable child parts"
    FINISHED_PRODUCT ||--o{ COMPONENT_REPLACEMENT : "after-delivery lifecycle"
    FINISHED_PRODUCT ||--o{ TRACEABILITY_EVENT : "event timeline"
```

---

## 3. Roles & Department Access Matrix

| Role / Department | Permissions & Modules |
|---|---|
| `ADMIN` (`ALL`) | Full access to all Production, Store, Quality, Traceability, Delivery, Replacement, User Management, Station Management, and Enterprise Audit Trail endpoints & UI screens. |
| `USER` / `PRODUCTION` | Production Dashboard, `.xlsx` BOM Upload & Preview, Auto Material Request generation & `100x20mm` Stickers (Print/Reprint/Config), Send to Store, Station Configuration & Child-Part Allocation, Station Scanning & Manual Entry, Station Completion, Final Submit to Quality, Traceability Search, Audit Logs (view related). |
| `USER` / `STORE` | Store Dashboard, Material Request Queue, QR Sticker Verification, Checklist Confirmation, `100x20mm` Sticker Printing/Reprint/Config, `SUBMIT TO PRODUCTION`, Traceability Search. |
| `USER` / `QUALITY` | Quality Dashboard, Pending & In-Progress Inspections, Per-Child-Part Inspection Verification & Rejection Reasons, `SUBMIT FINAL APPROVAL` (triggers Serial # & Final QR), Product Delivery Management, After-Sales Replacement Recording, Traceability Search. |

---

## 4. End-to-End Request & Child Part Lifecycle

```mermaid
flowchart LR
    A["Draft / BOM Uploaded"] --> B["Waiting for Store"]
    B --> C["Material Picking"]
    C --> D["Material Issued"]
    D --> E["Assembly In Progress"]
    E --> F["Station Completed (per station)"]
    F --> G["Waiting for Quality"]
    G --> H["Inspection In Progress"]
    H -->|"All parts verified OK"| I["Approved (Serial # & Final QR)"]
    H -->|"Part failed"| J["Rejected (NCR / Rework)"]
    J -->|"Rework"| E
    I --> K["Delivered"]
    K --> L["Replacement Recorded (Original preserved)"]
```

### Physical Child Part Serialization Rules
1. When a BOM row specifies `Component ID = CP001` and `Required Quantity = 5`, `master-data-service` acquires a pessimistic write lock on `component_sequences` for `CP001` and mints **5 globally unique physical child part IDs**: `CP001-0001` through `CP001-0005`.
2. Any subsequent BOM using `CP001` continues monotonically (`CP001-0006`+), ensuring **no child part QR identity is ever reused** across panels or requests.
3. On physical consumption in `production-service`:
   - `PRODUCTION_ORDER` row is locked via `@Lock(LockModeType.PESSIMISTIC_WRITE)`.
   - Validates `qrCodeId` matches the BOM & Order (`QR_WRONG_BOM`), is not already consumed anywhere (`QR_ALREADY_ASSIGNED`), and matches the current station's `allocatedStationId` (`WRONG_STATION`).
   - Marks `line.assigned = true` (`USED`) and removes it from Remaining Components immediately.

---

## 5. Sticker & Final QR Specification
- **Child Part Sticker Size**: `100 mm × 20 mm` (single-column linear A4 sheet OR direct `100 mm × 20 mm` thermal roll printer).
- **Layout**:
  - **LEFT SIDE**: `Panel Number`, `Component ID`, `Component Description`, `Quantity`, `Unit`, `Unique Child Part ID` (`CP001-0001`).
  - **RIGHT SIDE**: High-contrast QR code encoding the globally unique Child Part ID.
- **Features**: Print All, Individual Print, Reprint (captures reason + increments copy counter in `sticker_print_history`), Live Print Preview, Persistent Printer Configuration.
- **Final Product QR**: Opaque lookup token (`UT-FP-<UUID12>`) linked to Final Product Serial Number (`SN-<YYYYMMDD>-<SEQ>`). Never embeds raw internal secrets or PII inside the QR string itself.

---

## 6. Unified Audit Trail & Security Guarantees
- Every critical state transition emits an `EnterpriseAuditEvent` (`enterprise_audit_events`) capturing: `userId`, `userRole`, `department`, `action`, `previousStatus`, `newStatus`, `occurredAt`, `requestNumber`, `productSerialNumber`, `panelNumber`, and `details`.
- Approved & Delivered product genealogy records (`finished_products`, `genealogy_links`) cannot be modified or deleted. After-delivery failures append immutable `component_replacements` records while keeping original part records intact.
