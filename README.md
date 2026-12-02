# PaperTrail - Document Management System

A Java/Spring Boot 3 document management system with version control, audit logging, and role-based access control.

## Requirements

- JDK 17+
- Maven 3.9+

## Build & Run

```bash
# Build (includes 59 unit tests)
mvn clean package

# Run
java -jar target/papertrail-1.0.0.jar
```

**Server:** http://localhost:8080

## Demo Access

- **Admin:** `demo-admin@papertrail.demo`
- **Employee:** `demo-employee@papertrail.demo`
- **Auditor:** `demo-auditor@papertrail.demo`

## Features

- **Document Versioning** - Immutable versions with SHA-256 checksums
- **Audit Trail** - Append-only access logs
- **RBAC** - 13 fine-grained permissions across 3 roles
- **Email OTP** - Secure sign-in with 6-digit codes
- **REST API** - Full-featured JSON API
- **H2 Database** - Embedded by default; MySQL 8 optional

## Project Structure

```
src/main/java/com/papertrail/
├── config/           # Spring configuration
├── web/              # REST controllers & servlets
├── service/          # Business logic
├── dao/              # JDBC data access
├── entity/           # JPA entities
├── dto/              # Data transfer objects
├── exception/        # Exception handling
├── enums/            # Role & Permission enums
└── util/             # Utilities (hash, CSV, etc)
```

## Database

- **Default:** H2 file-based at `./data/papertrail.mv.db`
- **Migrations:** Flyway (V1 schema, V2 seed)
- **Reset:** Delete `./data/` and restart

## Configuration

| Property | Default | Purpose |
|----------|---------|---------|
| `server.port` | 8080 | Server port |
| `app.upload.max-mb` | 25 | Max file size (MB) |
| `RESEND_API_KEY` | - | Email provider key |
