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
| PostgreSQL         | 19 (`postgres:19-alpine3.24`, docker compose), Flyway per service |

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

## Endpoint API

Semua endpoint bisnis diakses lewat gateway `http://localhost:8080`. Kontrak lengkap ada di `openapi.yml` tiap service.
Cara termudah mencobanya: buka **Swagger UI terpusat** di http://localhost:8080/swagger-ui, pilih service
lewat dropdown *Select a definition*, lalu "Try it out" (request langsung lewat gateway).

| Method | Path (via gateway)                          | Service         | Keterangan                                                  | Auth                  |
|--------|---------------------------------------------|-----------------|-------------------------------------------------------------|-----------------------|
| GET    | `/api/v1/auth/me`                           | auth-service    | Username & role user yang login                             | Basic (`auth_db`)     |
| GET    | `/api/v1/accounts?page=0&size=20`           | journal-service | Daftar COA (urut kode, maks `size` 100)                     | terbuka / `lab`       |
| GET    | `/api/v1/accounts/{code}`                   | journal-service | Detail akun                                                 | terbuka / `lab`       |
| POST   | `/api/v1/accounts`                          | journal-service | Tambah akun (`code` 4–10 digit, `name`, `type`)             | terbuka / `lab`       |
| GET    | `/api/v1/journals?page=0&size=20`           | journal-service | Daftar jurnal (terbaru dulu)                                | terbuka / `lab`       |
| GET    | `/api/v1/journals/{id}`                     | journal-service | Detail jurnal beserta baris                                 | terbuka / `lab`       |
| POST   | `/api/v1/journals`                          | journal-service | Buat jurnal `DRAFT` (balance, periode OPEN, batas backdate) | terbuka / `lab`       |
| POST   | `/api/v1/journals/{id}/post`                | journal-service | Posting `DRAFT` → `POSTED` + tulis `ledger_entry`           | terbuka / `lab`       |
| GET    | `/api/v1/ledger/trial-balance?asOf=YYYY-MM-DD` | journal-service | Neraca saldo dari general ledger (sumber kebenaran)      | terbuka / `lab`       |
| GET    | `/api/v1/reports/trial-balance?asOf=YYYY-MM-DD` | report-service | Neraca saldo laporan (`source` LIVE/SNAPSHOT + `lastUpdatedAt`) | terbuka / `lab` |

"terbuka / `lab`" = tanpa autentikasi secara default; HTTP Basic `demo/demo123` bila dijalankan dengan profile `lab`.

Endpoint infrastruktur (langsung ke port masing-masing):

| Endpoint                                   | Keterangan                                                       |
|--------------------------------------------|------------------------------------------------------------------|
| `GET :8888/{application}/{profile}`        | Config Server, mis. `/journal-service/default`                   |
| `http://localhost:8761`                    | Dashboard Eureka (`/eureka/apps` untuk JSON/XML)                 |
| `GET :8080/actuator/gateway/routes`        | Route aktif di gateway (read-only)                               |
| `GET /actuator/health`, `/actuator/info`   | Health & info setiap service (publik)                            |
| `POST /actuator/refresh`                   | Muat ulang konfigurasi dari Config Server tanpa restart          |
| `GET /openapi.yml`, `/swagger-ui`          | Kontrak & Swagger UI per service di :8081, :8082, :8083          |
| `http://localhost:8080/swagger-ui`         | **Swagger UI terpusat** di gateway (pilih service lewat dropdown) |
| `GET :8080/{service}/openapi.yml`          | Kontrak service diambil lewat gateway, mis. `/journal-service/openapi.yml` |

## Data Seed & User Lab

Dibuat otomatis oleh Flyway saat service pertama kali start.

**User lab**

| Username | Password  | Role               | Disimpan di                                       |
|----------|-----------|--------------------|---------------------------------------------------|
| `budi`   | `secret`  | `ROLE_ACCOUNTANT`  | `auth_db` (`V20261203_0707__seed_users.sql`, hash BCrypt)     |
| `sari`   | `secret`  | `ROLE_AUDITOR`     | `auth_db` (`V20261203_0707__seed_users.sql`, hash BCrypt)     |
| `demo`   | `demo123` | `ROLE_ACCOUNTANT`  | in-memory journal/report-service (profile `lab`)  |

**Chart of Accounts** (`journal_db`, `V20261203_0713__seed_lab_data.sql`)

| Kode | Nama                  | Tipe      | Saldo normal |
|------|-----------------------|-----------|--------------|
| 1101 | Kas                   | ASSET     | DEBIT        |
| 1102 | Bank                  | ASSET     | DEBIT        |
| 1201 | Piutang Usaha         | ASSET     | DEBIT        |
| 1301 | Persediaan            | ASSET     | DEBIT        |
| 2101 | Utang Usaha           | LIABILITY | CREDIT       |
| 3101 | Modal Disetor         | EQUITY    | CREDIT       |
| 4101 | Penjualan             | REVENUE   | CREDIT       |
| 5101 | Harga Pokok Penjualan | EXPENSE   | DEBIT        |
| 6101 | Beban Gaji            | EXPENSE   | DEBIT        |
| 6201 | Beban Sewa            | EXPENSE   | DEBIT        |

**Periode**: bulanan `2026-01` s.d. `2027-12`, semuanya `OPEN`.

**Jurnal contoh** (semua `POSTED`)

| No           | Tanggal    | Keterangan                              | Debit                        | Kredit                     |
|--------------|------------|-----------------------------------------|------------------------------|----------------------------|
| JV-2026-0001 | 2026-11-02 | Setoran modal awal ke rekening bank     | 1102 Bank 500.000.000        | 3101 Modal 500.000.000     |
| JV-2026-0002 | 2026-11-05 | Pembelian persediaan secara kredit      | 1301 Persediaan 120.000.000  | 2101 Utang 120.000.000     |
| JV-2026-0003 | 2026-11-10 | Penjualan kredit kepada pelanggan       | 1201 Piutang 80.000.000      | 4101 Penjualan 80.000.000  |
| JV-2026-0004 | 2026-11-10 | Pengakuan harga pokok penjualan         | 5101 HPP 50.000.000          | 1301 Persediaan 50.000.000 |
| JV-2026-0005 | 2026-11-25 | Pembayaran gaji karyawan November 2026  | 6101 Beban Gaji 25.000.000   | 1102 Bank 25.000.000       |

Nomor jurnal berikutnya diambil dari sequence `journal_entry_no_seq` (mulai `JV-<tahun>-0006`).

## Menjalankan

### Cara cepat (satu command)

```bash
./start-all.sh                       # PostgreSQL + semua service (build otomatis bila jar belum ada)
POSTGRES_PORT=55432 ./start-all.sh   # bila port 5432 sudah dipakai PostgreSQL lokal
./start-all.sh --build               # build ulang dulu (tanpa test)

./stop-all.sh                        # hentikan semua service, PostgreSQL tetap jalan
./stop-all.sh --db                   # sekaligus matikan container PostgreSQL (volume tetap ada)
```

`start-all.sh` menjalankan PostgreSQL → config-server & eureka-server → auth/journal/report → gateway. Script menunggu
setiap service `UP`, lalu menunggu gateway bisa me-routing lewat Eureka. Log & PID ada di `logs/<service>.log` dan
`logs/<service>.pid`. Script menolak start bila port service sudah dipakai.

Langkah manual per service (terminal terpisah) dijelaskan di bawah.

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

**PostgreSQL 19** (`postgres:19-alpine3.24`). Mulai image PostgreSQL 18, data disimpan di
`/var/lib/postgresql/<major>/docker`, sehingga volume `postgres19-data` di-mount ke `/var/lib/postgresql`
(bukan lagi `/var/lib/postgresql/data`).

Upgrade dari versi lama (PostgreSQL 17, volume `postgres-data`): data lama tidak bisa dibaca PostgreSQL 19 tanpa
`pg_upgrade`. Untuk lab cukup mulai dari volume baru, karena Flyway akan membuat skema & data seed ulang:

```bash
docker compose down                                  # hentikan container lama
docker volume rm belajar-sesi8_postgres-data         # opsional: hapus volume PG17 lama
POSTGRES_PORT=55432 docker compose up -d --wait      # volume postgres19-data baru
```

Migrasi Flyway memakai format `VYYYYMMDD_HHMM__description.sql` (mis. `V20261203_0706__create_users.sql`).
Format tahun-bulan-tanggal menjaga urutan versi tetap benar saat ganti bulan atau tahun. Jika database dibuat dengan
nama migrasi lama (`V1__`, `V2__`), reset dulu: `docker compose down -v`.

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

**Dari IntelliJ** (Run configuration Spring Boot per `*Application`):

1. Jalankan sesuai urutan yang sama: `ConfigServerApplication` dulu, tunggu sampai `:8888` siap, baru service lain.
2. Bila PostgreSQL dijalankan di port selain 5432 (mis. `POSTGRES_PORT=55432`), tambahkan environment variable
   `DB_PORT=55432` di run configuration `AuthServiceApplication`, `JournalServiceApplication` dan
   `ReportServiceApplication`.
3. Working directory boleh root project atau folder module: config-server mencari `../config-repo` lalu `./config-repo`.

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

## Hasil Verifikasi End-to-End

Dijalankan pada 03/12/2026 dengan keenam aplikasi aktif (Java 25, Boot 4.2.0, Cloud 2026.0.0, PostgreSQL di container).

**Eureka registry** — 4 aplikasi UP:

```
AUTH-SERVICE     192.168.1.4:auth-service:8081     UP
JOURNAL-SERVICE  192.168.1.4:journal-service:8082  UP
REPORT-SERVICE   192.168.1.4:report-service:8083   UP
GATEWAY          192.168.1.4:gateway:8080          UP
```

**Auth lewat gateway**

```
curl -u budi:secret :8080/api/v1/auth/me  -> {"username":"budi","roles":["ROLE_ACCOUNTANT"]}
curl -u sari:secret :8080/api/v1/auth/me  -> {"username":"sari","roles":["ROLE_AUDITOR"]}
curl :8080/api/v1/auth/me (tanpa login)   -> 401
```

**Neraca saldo** `GET :8080/api/v1/reports/trial-balance?asOf=2026-11-30` → `source: LIVE`, `balanced: true`

| Akun                       | Debit       | Kredit      |
|----------------------------|------------:|------------:|
| 1102 Bank                  | 475.000.000 |           0 |
| 1201 Piutang Usaha         |  80.000.000 |           0 |
| 1301 Persediaan            |  70.000.000 |           0 |
| 2101 Utang Usaha           |           0 | 120.000.000 |
| 3101 Modal Disetor         |           0 | 500.000.000 |
| 4101 Penjualan             |           0 |  80.000.000 |
| 5101 Harga Pokok Penjualan |  50.000.000 |           0 |
| 6101 Beban Gaji            |  25.000.000 |           0 |
| **Total**                  | **700.000.000** | **700.000.000** |

**Load balancing** — instance kedua journal-service di :8092, dihitung dari access log instance :8092:

| Pemanggil                         | Request | Diterima :8092 |
|-----------------------------------|--------:|---------------:|
| report-service (`http://journal-service`) | 10 | 5 (round-robin) |
| gateway (`lb://journal-service`)  |      10 |              5 |

Instance baru mulai menerima traffic ±60–90 detik setelah terdaftar (cache registry Eureka client + cache LoadBalancer).

**Refresh konfigurasi tanpa restart** — jurnal bertanggal 2026-11-28 (5 hari ke belakang):

```
allow-backdate-days: 7  -> POST /api/v1/journals                 -> 201 Created
edit config-repo -> 3   -> POST :8082/actuator/refresh           -> ["accounting.posting.allow-backdate-days"]
allow-backdate-days: 3  -> POST /api/v1/journals                 -> 422 "melewati batas backdate 3 hari (paling awal 2026-11-30)"
```

**Failover** — instance :8082 dimatikan, 6 request ke `/api/v1/accounts` lewat gateway:

```
langsung setelah dimatikan     : 500 200 500 200 500 200   (instance mati masih ada di cache)
setelah registry diperbarui    : 200 200 200 200 200 200   (±70 detik)
```

**Read model saat journal-service mati semua**

```
asOf=2026-11-30 (pernah disalin)  -> 200 source: SNAPSHOT, lastUpdatedAt: 2026-12-03T00:22:04Z, 8 baris
asOf=2026-10-31 (belum disalin)   -> 503 "journal-service tidak tersedia dan belum ada snapshot untuk 2026-10-31"
```

**Build & test**: `./mvnw clean verify` → 33 test, 0 gagal, 0 dilewati (Docker aktif).

## Troubleshooting

| Gejala | Penyebab | Solusi |
|--------|----------|--------|
| `FATAL: password authentication failed for user "auth"` padahal container sehat | Port DB di IPv4 dipakai proses lain (PostgreSQL lokal, SSH tunnel). Docker hanya mendengarkan di IPv6, sehingga `localhost` dari Java masuk ke proses lain | Cek `lsof -iTCP:<port> -sTCP:LISTEN`; pakai port kosong: `POSTGRES_PORT=55432 docker compose up -d` dan `DB_PORT=55432` |
| Container `autochem-postgres` langsung `Exited (1)`, log: `there appears to be PostgreSQL data in: /var/lib/postgresql/data (unused mount/volume)` | Image PostgreSQL 18+ tidak lagi memakai `/var/lib/postgresql/data`; volume lama (PG17) masih di-mount ke path tersebut | Mount volume ke `/var/lib/postgresql` dengan volume baru (`postgres19-data`, sudah di `docker-compose.yml`), lalu `docker compose up -d` |
| Log: `Using PostgreSQL 19.0 which is newer than the version Flyway has been verified with` | Flyway baru diverifikasi resmi sampai PostgreSQL 18 | Hanya warning; migrasi tetap berjalan. Hilang setelah Flyway mendukung PG19 |
| Flyway gagal validasi: `Detected applied migration not resolved locally` | Database dibuat dengan nama migrasi lama (`V1__`, `V2__`), kemudian file migrasi di-rename | Lab: `docker compose down -v` lalu start ulang agar Flyway migrasi dari awal |
| Service tidak muncul di Eureka beberapa detik setelah start | Registrasi pertama berjalan setelah heartbeat awal | Tunggu ±30 detik, cek http://localhost:8761 |
| Instance baru tidak menerima traffic | Client menyimpan cache registry (fetch Eureka 30 detik + cache LoadBalancer ±35 detik) | Tunggu ±60–90 detik; bukan error |
| Sebagian request `500` setelah satu instance dimatikan | Instance mati masih ada di cache client sampai di-evict | Tunggu registry diperbarui; solusi permanen: retry & circuit breaker (Sesi 9) |
| `/api/v1/auth/me` mengembalikan role tambahan `FACTOR_PASSWORD` | Spring Security 7 menambahkan authority faktor autentikasi (dukungan MFA) | Sudah difilter: `/me` hanya mengembalikan authority berawalan `ROLE_` |
| `GET /actuator/gateway/routes` → 404 | Endpoint gateway tidak aktif secara default di Spring Cloud Gateway versi ini | Sudah diaktifkan di `config-repo/gateway.yml`: `management.endpoint.gateway.access: read-only` |
| Service start tanpa konfigurasi DB / `Failed to configure a DataSource: 'url' attribute is not specified` | (a) Config Server belum jalan, atau (b) Config Server jalan tapi tidak menemukan `config-repo` sehingga mengembalikan `propertySources: []`. `optional:configserver:` membuat service tetap start tanpa config | Start `config-server` lebih dulu. Cek `curl :8888/auth-service/default`: `propertySources` harus berisi `config-repo/auth-service.yml` |
| Config Server tidak menemukan file config (`propertySources: []`) | `search-locations` relatif terhadap working directory. Lokasi yang dicari: `file:../config-repo` (dari folder `config-server/`) dan `file:./config-repo` (dari root project / IntelliJ) | Jalankan dari salah satu folder tersebut, atau set `CONFIG_REPO_LOCATION=file:/path/absolut/config-repo` |
| `FATAL: password authentication failed` saat run dari IntelliJ | Run configuration tidak memakai `DB_PORT`, sehingga service ke PostgreSQL lokal di 5432 | Tambahkan env `DB_PORT=<POSTGRES_PORT>` (mis. `55432`) di run configuration auth/journal/report |
| Integration test dilewati (`Skipped`) | Docker tidak aktif (`@Testcontainers(disabledWithoutDocker = true)`) | Nyalakan Docker lalu jalankan ulang `./mvnw verify` |
| Aplikasi gagal start: Spring Cloud tidak kompatibel | Versi Spring Cloud tidak cocok dengan Spring Boot | Boot 4.2 → Cloud `2026.0.x`; Boot 4.0 → `2025.1.x`; Boot 3.5 → `2025.0.x` |

## Test

| Module          | Test                                                                                          |
|-----------------|-----------------------------------------------------------------------------------------------|
| config-server   | config-repo tersaji di `/journal-service/default`                                             |
| eureka-server   | registry `/eureka/apps` aktif                                                                 |
| auth-service    | `@WebMvcTest` `/me`; integration (Testcontainers): Flyway + JdbcUserDetailsManager + Basic    |
| journal-service | unit `PostingPolicy`, `TrialBalance`; lab security; integration: seed, posting, 400/404/422   |
| report-service  | unit fallback snapshot; integration: `lb://` via SimpleDiscoveryClient + stub, 503            |
| gateway         | routing setiap path ke service yang benar (stub) + 404 untuk path tak dikenal                 |

> Integration test (Testcontainers) memakai image yang sama dengan docker compose: `postgres:19-alpine3.24`.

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
