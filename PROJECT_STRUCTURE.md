# Project Structure & Code Organization

## Directory Layout

```
papertrail-java-rubric-source/
├── pom.xml                              # Maven build configuration
├── README.md                            # Quick start guide
├── .gitignore                           # Git ignore rules
│
└── src/main/
    ├── java/com/papertrail/
    │   ├── PaperTrailApplication.java  # @SpringBootApplication entry point
    │   │
    │   ├── config/
    │   │   ├── JdbcConfig.java         # NamedParameterJdbcTemplate bean
    │   │   └── WebConfig.java          # SPA fallback resource handler
    │   │
    │   ├── web/
    │   │   ├── AuthController.java     # /api/auth/* endpoints
    │   │   ├── DocumentController.java # /api/documents/* endpoints
    │   │   ├── AdminController.java    # /api/admin/* endpoints
    │   │   ├── AuditorController.java  # /api/auditor/* endpoints
    │   │   ├── HealthController.java   # /api/health endpoint
    │   │   ├── SpaController.java      # /app/* SPA routing
    │   │   ├── HealthServlet.java      # @WebServlet /api/servlet-health
    │   │   ├── RequestLoggingFilter.java # @WebFilter HTTP logging
    │   │   ├── SecurityHeadersFilter.java # @WebFilter security headers
    │   │   └── AppContextListener.java  # @WebListener lifecycle events
    │   │
    │   ├── servlet/
    │   │   ├── DownloadServlet.java    # @WebServlet /servlet/download (raw byte stream)
    │   │   └── AuditExportServlet.java # @WebServlet /servlet/audit-export (CSV export)
    │   │
    │   ├── service/
    │   │   ├── AuthService.java        # Session & RBAC interface
    │   │   ├── AuthServiceImpl.java     # Authentication implementation
    │   │   ├── OtpService.java         # OTP verification interface
    │   │   ├── OtpServiceImpl.java      # OTP with rate-limiting
    │   │   ├── EmailService.java       # Email delivery interface
    │   │   ├── EmailServiceImpl.java    # Strategy pattern context
    │   │   ├── EmailProvider.java      # Strategy interface
    │   │   ├── ResendEmailProvider.java # Real email delivery (HTTPS)
    │   │   ├── ConsoleEmailProvider.java # Dev fallback (console print)
    │   │   ├── DocumentService.java    # Document operations interface
    │   │   ├── DocumentServiceImpl.java # Upload, version, checksums
    │   │   ├── AdminService.java       # Admin operations interface
    │   │   ├── AdminServiceImpl.java    # Users, roles, categories
    │   │   ├── AuditorService.java     # Audit queries interface
    │   │   ├── AuditorServiceImpl.java  # Read-only audit access
    │   │   ├── AuditService.java       # Async audit logging interface
    │   │   ├── AsyncAuditService.java  # Non-blocking audit writes (4-thread pool)
    │   │   └── DemoSeeder.java         # Initialize demo data
    │   │
    │   ├── dao/                        # ALL SQL lives here (JDBC)
    │   │   ├── GenericDao.java         # Generic DAO interface (find, insert, delete)
    │   │   ├── UserDao.java            # User CRUD operations
    │   │   ├── DocumentDao.java        # Document CRUD + search
    │   │   ├── DocumentVersionDao.java # Version management + duplicates
    │   │   ├── AuditLogDao.java        # Append-only audit events
    │   │   ├── AccessLogDao.java       # Access history queries
    │   │   ├── CategoryDao.java        # Category management
    │   │   ├── SessionDao.java         # Session token management
    │   │   ├── OtpChallengeDao.java    # OTP challenge storage
    │   │   └── PermissionDao.java      # Role-permission lookup
    │   │
    │   ├── entity/
    │   │   ├── BaseEntity.java         # Abstract base (inheritance)
    │   │   ├── User.java               # User entity
    │   │   ├── Document.java           # Document entity
    │   │   ├── DocumentVersion.java    # Document version entity
    │   │   ├── Category.java           # Category entity
    │   │   ├── AuditEvent.java         # Audit log entity
    │   │   ├── Session.java            # Session entity
    │   │   └── OtpChallenge.java       # OTP challenge entity
    │   │
    │   ├── dto/
    │   │   ├── ApiResponse<T>          # Generic API response wrapper
    │   │   ├── PageResult<T>           # Paginated response wrapper
    │   │   ├── DocumentDto.java        # Document DTO
    │   │   ├── DocumentDetail.java     # Document with versions
    │   │   ├── VersionDto.java         # Version DTO
    │   │   ├── PublicUser.java         # User DTO (safe export)
    │   │   └── Requests.java           # Request DTOs
    │   │
    │   ├── enums/
    │   │   ├── Role.java               # Admin, Employee, Auditor
    │   │   └── Permission.java         # 13 fine-grained permissions
    │   │
    │   ├── exception/
    │   │   ├── PaperTrailException.java # Base exception
    │   │   ├── AccessDeniedException.java
    │   │   ├── ConflictException.java
    │   │   ├── DuplicateDocumentException.java
    │   │   ├── EmailNotConfiguredException.java
    │   │   └── GlobalExceptionHandler.java # @ControllerAdvice error mapping
    │   │
    │   └── util/
    │       ├── HashUtil.java           # PBKDF2 hashing
    │       ├── FileUtil.java           # File operations (try-with-resources)
    │       ├── CsvUtil.java            # CSV export formatting
    │       ├── PdfUtil.java            # PDF generation (seeding)
    │       ├── DocumentComparators.java # Sort chains (updatedAt, title)
    │       └── EntityUtils.java        # Optional utilities
    │
    └── resources/
        ├── application.properties       # H2 profile (default)
        ├── application-mysql.properties # MySQL 8 profile
        ├── db/migration/
        │   ├── V1__schema.sql          # 9 tables (portable H2/MySQL)
        │   └── V2__seed.sql            # Demo data initialization
        └── static/                      # Frontend (3D site + SPA)
            ├── index.html              # 3D marketing site
            └── app/                    # Single Page Application
                ├── index.html          # SPA entry (hash routing)
                ├── js/                 # Frontend logic
                ├── css/                # Styling
                └── assets/             # Images, fonts, etc
```

## Code Quality Standards

### Layering Rules
- **Controllers/Servlets** → Never touch the database directly
- **Services** → Never write SQL; call DAOs only
- **DAOs** → ALL SQL lives here exclusively
- **DTOs** → Data transfer between layers
- **Entities** → Database model representation

### Key Design Patterns

1. **Generic DAO Pattern** - `GenericDao<T, ID>` base interface
2. **Strategy Pattern** - `EmailProvider` (Resend vs Console)
3. **Template Method** - Service layer defines RBAC workflow
4. **Dependency Injection** - Spring @Autowired or constructor injection
5. **Builder Pattern** - Fluent API in DAOs (NamedParameterJdbcTemplate)

### Database Access

- **JdbcTemplate** - Spring's JDBC abstraction (PreparedStatement/ResultSet)
- **NamedParameterJdbcTemplate** - Named parameter queries
- **batchUpdate()** - Batch inserts (demo seeding)
- **ResultSetExtractor** - Single-query document+versions join

### Transaction Management

- `@Transactional` on service methods that modify data
- **Atomic operations**: Document create (row + version + file move)
- **Deliberate non-transactional**: OTP verify (each attempt must commit)
- **noRollbackFor**: OTP request with EmailNotConfiguredException (dev fallback)

### Exception Handling

- **PaperTrailException** - Base exception hierarchy
- **@ControllerAdvice** - Centralized error mapping → HTTP status codes
- **Status codes**: 400 (validation), 401 (auth), 403 (denied), 409 (conflict), 429 (rate-limited)

### RBAC Implementation

- **Live permission lookup** - `AuthService.requirePermission(Permission)` per request
- **Server-side only** - UI hides buttons; server denies on endpoint
- **13 permissions** - Across 3 roles (Admin, Employee, Auditor)
- **Demo isolation** - `is_demo` scoping in every DAO query

## Build & Deployment

```bash
# Clean build with tests
mvn clean package

# Skip tests for faster builds
mvn clean package -DskipTests=true

# Run the JAR
java -jar target/papertrail-1.0.0.jar

# MySQL profile
java -jar target/papertrail-1.0.0.jar --spring.profiles.active=mysql
```

## Configuration Management

- **application.properties** - Default (H2) profile
- **application-mysql.properties** - MySQL 8 profile
- **Environment variables** - `RESEND_API_KEY`, `DB_HOST`, `DB_PORT`, `DB_USER`, `DB_PASSWORD`
- **No hardcoded secrets** - See `.env.example` for reference

## Testing

- **59 JUnit 5 tests** - All green, 0 failures
- **In-memory H2** - Test database (not affected by production data)
- **MockMvc or @SpringBootTest** - Test controllers and services
- **Integration tests** - Full Spring context bootstrap

## Performance Optimization

- **Connection pooling** - HikariCP (10 max, 2 min idle)
- **Async audit logging** - 4-thread pool, non-blocking writes
- **Batch inserts** - Demo seeding via `batchUpdate()`
- **Index-friendly queries** - Foreign keys and document ID lookups
- **Static resource caching** - SPA served with cache headers

## Security Practices

- **SQL injection prevention** - Parameterized queries (PreparedStatement)
- **PBKDF2 hashing** - OTP codes hashed with salt
- **httpOnly cookies** - Session token in `pt_session` (not JS-accessible)
- **CORS headers** - Set by `SecurityHeadersFilter`
- **Rate limiting** - OTP: 5 requests per 10 minutes per IP
- **No passwords** - Email OTP only
