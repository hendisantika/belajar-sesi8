# belajar-sesi8

Belajar Sesi 8 - Spring Boot Training: **Microservice Boundaries — Auth, Journal & Reporting**.

Aplikasi akuntansi (`autochem-accounting`) dipecah menjadi tiga service di belakang API Gateway, dengan
Eureka (service discovery) dan Config Server (konfigurasi terpusat).

- Arsitektur, diagram boundary, kepemilikan data, kontrak & risiko: **[docs/architecture.md](docs/architecture.md)**
- Kontrak API (contract-first): [`auth-service/openapi.yml`](auth-service/openapi.yml),
  [`journal-service/openapi.yml`](journal-service/openapi.yml), [`report-service/openapi.yml`](report-service/openapi.yml)

## Stack

| Komponen           | Versi                                   |
|--------------------|-----------------------------------------|
| Java               | 25                                      |
| Spring Boot        | 4.2.0                                   |
| Spring Cloud       | 2026.0.0 (pasangan Boot 4.2)            |
| springdoc-openapi  | 3.2.1                                   |
| PostgreSQL         | 17 (docker compose), Flyway per service |

> Pasangan versi: Spring Cloud `2025.0.x` → Boot 3.5, `2025.1.x` → Boot 4.0, `2026.0.x` → Boot 4.2.

## Struktur Repository

```
belajar-sesi8/
├── pom.xml               # parent: versi Spring Boot & BOM Spring Cloud
├── docker-compose.yml    # PostgreSQL: auth_db, journal_db, report_db
├── config-repo/          # konfigurasi terpusat (repo Git di production)
│   ├── application.yml   #   dipakai semua service
│   ├── auth-service.yml
│   ├── journal-service.yml
│   ├── report-service.yml
│   └── gateway.yml
├── config-server/        :8888
├── eureka-server/        :8761
├── gateway/              :8080   satu pintu masuk untuk client
├── auth-service/         :8081   user, role, login (/api/v1/auth/me)
├── journal-service/      :8082   COA, jurnal, posting, ledger, trial balance
└── report-service/       :8083   trial balance via journal-service (+ read model)
```

## Menjalankan

### 1. Database

```bash
docker compose up -d
```

Jika port 5432 sudah dipakai (PostgreSQL lokal, SSH tunnel, dll.), pakai port lain dan beri tahu service:

```bash
POSTGRES_PORT=55432 docker compose up -d
export DB_PORT=55432
```

> Pastikan port benar-benar kosong untuk IPv4 **dan** IPv6 (`lsof -iTCP:<port> -sTCP:LISTEN`). Jika ada proses lain
> mendengarkan di IPv4, `localhost` dari Java bisa diarahkan ke proses tersebut, bukan ke container.

### 2. Build

```bash
./mvnw clean package          # build + test (integration test butuh Docker; dilewati otomatis bila tidak ada)
```

### 3. Start (urutan: config → eureka → service → gateway, masing-masing di terminal terpisah)

```bash
cd config-server   && ../mvnw spring-boot:run     # 1. :8888 konfigurasi
cd eureka-server   && ../mvnw spring-boot:run     # 2. :8761 registry
cd auth-service    && ../mvnw spring-boot:run     # 3. :8081
cd journal-service && ../mvnw spring-boot:run     # 4. :8082
cd report-service  && ../mvnw spring-boot:run     # 5. :8083
cd gateway         && ../mvnw spring-boot:run     # 6. :8080
```

Variabel lingkungan yang bisa diatur: `DB_HOST`, `DB_PORT`, `SERVER_PORT`, `CONFIG_SERVER_URL`, `EUREKA_URL`,
`AUTH_DB_PASS`, `JOURNAL_DB_PASS`, `REPORT_DB_PASS` (default lab ada di `config-repo/*.yml`).

## Verifikasi (Step 14)

Dashboard Eureka: http://localhost:8761 → `AUTH-SERVICE`, `JOURNAL-SERVICE`, `REPORT-SERVICE`, `GATEWAY` status UP.

```bash
curl http://localhost:8888/journal-service/default                       # config server membaca config-repo
curl -u budi:secret http://localhost:8080/api/v1/auth/me                  # -> auth
# {"username":"budi","roles":["ROLE_ACCOUNTANT"]}
curl "http://localhost:8080/api/v1/accounts?size=5"                       # -> journal
curl "http://localhost:8080/api/v1/reports/trial-balance?asOf=2026-11-30" # -> report -> journal (via Eureka)
# {"asOf":"2026-11-30","source":"LIVE","lastUpdatedAt":"...","totalDebit":700000000.00,"totalCredit":700000000.00,"balanced":true,...}
curl http://localhost:8080/actuator/gateway/routes                        # route aktif di gateway
```

Contoh membuat & memposting jurnal:

```bash
curl -X POST http://localhost:8080/api/v1/journals -H 'Content-Type: application/json' -d '{
  "entryDate": "2026-12-01", "description": "Bayar sewa gudang Desember",
  "lines": [ {"accountCode": "6201", "debit": 15000000}, {"accountCode": "1102", "credit": 15000000} ] }'
curl -X POST http://localhost:8080/api/v1/journals/{id}/post
```

Aturan bisnis yang ditolak dengan `422`: jurnal tidak balance, tanggal di masa depan, melewati batas backdate
(`accounting.posting.allow-backdate-days`), periode CLOSED, posting ulang.

## Scale & Refresh Konfigurasi (Step 15)

```bash
# Instance kedua journal-service di port lain
cd journal-service && SERVER_PORT=8092 ../mvnw spring-boot:run
#   Eureka: JOURNAL-SERVICE (2 instance)
#   Gateway & report-service membagi request bergantian (client-side load balancing)
#   Catatan: client baru "melihat" instance baru setelah cache registry diperbarui (±30–60 detik)

# Ubah konfigurasi tanpa restart
#   1. edit config-repo/journal-service.yml -> allow-backdate-days: 3
#   2. minta service memuat ulang konfigurasi:
curl -X POST http://localhost:8082/actuator/refresh
#   ["accounting.posting.allow-backdate-days"]
#   Bean @ConfigurationProperties (PostingProperties) langsung memakai nilai baru.
#   Banyak instance sekaligus: Spring Cloud Bus (Kafka/RabbitMQ).
```

Jika semua instance journal-service mati, `report-service` tetap menjawab dari read model di `report_db`
(`"source":"SNAPSHOT"` + `lastUpdatedAt` lama), atau `503` bila tanggal tersebut belum pernah disalin.

## Profile `lab` (HTTP Basic)

```bash
cd journal-service && SPRING_PROFILES_ACTIVE=lab ../mvnw spring-boot:run
curl -u demo:demo123 "http://localhost:8080/api/v1/accounts?size=5"
```

HTTP Basic **hanya untuk lab**: kredensial dikirim setiap request, tanpa expiry/SSO/MFA. Diganti JWT/OIDC di Sesi 10.

## Test

| Module          | Test                                                                                          |
|-----------------|-----------------------------------------------------------------------------------------------|
| config-server   | config-repo tersaji di `/journal-service/default`                                             |
| eureka-server   | registry `/eureka/apps` aktif                                                                 |
| auth-service    | `@WebMvcTest` `/me`; integration (Testcontainers): Flyway + JdbcUserDetailsManager + Basic    |
| journal-service | unit `PostingPolicy`, `TrialBalance`; lab security; integration: seed, posting, 400/404/422   |
| report-service  | unit fallback snapshot; integration: `lb://` via SimpleDiscoveryClient + stub, 503            |
| gateway         | routing setiap path ke service yang benar (stub) + 404 untuk path tak dikenal                 |

## Checklist Spring Cloud

- [x] Config server membaca config-repo (`curl /journal-service/default`)
- [x] Eureka dashboard menampilkan 4 instance UP
- [x] journal-service terdaftar & membaca config
- [x] auth-service: `/api/v1/auth/me` dengan user lab
- [x] report-service memanggil journal-service lewat nama
- [x] Gateway meneruskan `/auth`, `/accounts`, `/journals`, `/reports`
- [x] Instance kedua journal-service dibagi beban
- [x] Refresh konfigurasi tanpa restart berhasil

## Deliverable Sesi 8

- [x] Diagram service boundary + Eureka, Config Server, Gateway → [docs/architecture.md](docs/architecture.md)
- [x] 3 service (auth, journal, report) dapat start independen
- [x] Kontrak tiap service terdokumentasi (`openapi.yml` + Swagger UI)
- [x] Owner data tiap service jelas (database per service)
