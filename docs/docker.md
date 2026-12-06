# Local MySQL with Docker Compose

This setup runs **only MySQL in a container**. Java 17, Maven and the JavaFX/JFoenix application stay on the host. It is a local development/demo setup, not a production deployment or a containerized GUI.

## Requirements and first start

Install Docker with the Compose plugin (Docker Desktop using Linux containers on Windows/macOS), and start the Docker engine. Run these commands from the repository root:

```powershell
docker --version
docker compose version
Copy-Item .env.example .env
```

On Linux/macOS, use `cp .env.example .env` for the last command. Edit `.env` locally: replace both password placeholders with different, unique passwords and keep `EPMT_MYSQL_USER` as a non-root database user. Do not share or commit `.env`. For passwords containing `$` or `#`, use single-quoted dotenv values so Compose treats them literally; an embedded single quote needs dotenv escaping. Do not source or execute the file as a shell script.

```powershell
docker compose config --quiet
docker compose pull epmt-mysql
docker compose up -d --wait --wait-timeout 240 epmt-mysql
docker compose ps
```

`config --quiet` validates without printing the resolved passwords. Avoid sharing plain `docker compose config`, container environment output or `.env` contents. `up --wait` fails if the service cannot become healthy. The health check runs `SELECT 1` over TCP against `epmtdb` with the configured application user and password; it does not merely check that the MySQL process exists.

The official image is pinned to **`mysql:8.4.13.1`**, an explicitly verified MySQL 8.4 LTS tag. See the [official image documentation and tags](https://hub.docker.com/_/mysql). There is no custom Dockerfile: Compose pulls this existing image from Docker Hub and creates the database container.

## Configuration and host application

| Setting | Purpose |
| --- | --- |
| `EPMT_MYSQL_USER` | Non-root MySQL user created on first initialization; mapped to `MYSQL_USER` |
| `EPMT_MYSQL_PASSWORD` | Its password; mapped to `MYSQL_PASSWORD` |
| `EPMT_MYSQL_ROOT_PASSWORD` | Separate root password; mapped to `MYSQL_ROOT_PASSWORD`; never needed by the Java application |
| `EPMT_MYSQL_PORT` | Published host port; default `3307`, bound only to `127.0.0.1` |
| `EPMT_MYSQL_URL` | Host Java JDBC URL; Compose does not consume or export this value |

Database name: **`epmtdb`**. Service: **`epmt-mysql`**. Default Compose project: **`epmt-local`**. The named volume is normally `epmt-local_epmt-mysql-data`. Use `docker compose -p <unique-project> ...` consistently if you need a separate project, and choose another host port to avoid collisions. No fixed container name is used.

**A desktop application on the host connects to `localhost:3307`, not `epmt-mysql:3306`.** The service hostname is only for clients inside the Compose network. If you change the host port, update the JDBC URL separately; the container port stays `3306`.

Compose reads `.env` for its own configuration but does not set environment variables in IntelliJ or the host shell. Set these three variables in the Java run configuration, or in the shell that starts Maven/Java, using the same application credentials as `.env`.

PowerShell (password entered without echo or shell-history storage):

```powershell
$env:EPMT_MYSQL_URL = 'jdbc:mysql://localhost:3307/epmtdb?connectTimeout=3000&socketTimeout=5000'
$env:EPMT_MYSQL_USER = 'epmt_app'
$env:EPMT_MYSQL_PASSWORD = [System.Net.NetworkCredential]::new('', (Read-Host 'Application database password from .env' -AsSecureString)).Password
```

Bash:

```bash
export EPMT_MYSQL_URL='jdbc:mysql://localhost:3307/epmtdb?connectTimeout=3000&socketTimeout=5000'
export EPMT_MYSQL_USER='epmt_app'
read -r -s -p 'Application database password from .env: ' EPMT_MYSQL_PASSWORD
export EPMT_MYSQL_PASSWORD
```

Then follow the existing [host application launch instructions](../README.md#running-the-application-java-17--javafx--jfoenix). No Java code, JavaFX launch settings or JDBC defaults are changed by this increment. Starting the container alone does not change an already running IDE's environment.

## Initialization, persistence and compatibility

The existing `epmtdb.sql` is mounted read-only at `/docker-entrypoint-initdb.d/01-epmtdb.sql`. On the **first start with an empty named volume**, the image creates `epmtdb`, grants the application user privileges on that database, and imports the dump. Its seven tables are `admin`, `admin_auth`, `client`, `employee`, `employee_auth`, `project_info` and `project_task`.

The legacy SQL dump includes demonstration data and demonstration login credentials. They are for local demos only and are not secure production authentication. Database connection credentials in `.env` are separate from the GUI's legacy account credentials. Plaintext GUI password storage is unchanged.

MySQL uses `--lower-case-table-names=1` from first initialization because the dump creates lowercase table names while existing Java queries mix uppercase and lowercase. Keep this option stable for the volume's lifetime; it cannot be changed safely on an already initialized MySQL data directory.

**Initialization scripts do not run again when the volume already contains a database.** Changing `epmtdb.sql`, `.env` passwords or the configured username does not migrate an existing volume or change its stored users/passwords. Keep the original credentials for that volume; for a separate fresh demo, choose a new Compose project name and an unused host port. Do not delete an existing developer volume to troubleshoot initialization.

```powershell
docker compose stop
docker compose start --wait --wait-timeout 240
docker compose down
```

`stop` keeps the container and data. `down` removes this project's container/network but retains its named database volume. A subsequent `up` reuses the data. **Do not add `-v` to `down`** when preserving data. The Docker daemon and local `.env` should be accessible only to trusted local users; environment injection is not a production secret-management system.

## Verification and existing tests

Check the schema as the application database user without putting its password in the command line (enter the application password when prompted):

```powershell
docker compose exec epmt-mysql mysql --protocol=TCP -h 127.0.0.1 -u epmt_app -p epmtdb -e 'SELECT 1; SHOW TABLES;'
```

Replace `epmt_app` if you configured another application username. This checks database availability/schema only; it does not prove that a real GUI login succeeded.

After exporting the host JDBC settings above, run the three existing opt-in integration classes:

```powershell
mvn -Depmt.mysql.integration=true "-Dtest=MySqlProjectCreationIntegrationTest,MySqlTaskAssignmentIntegrationTest,MySqlTaskStateIntegrationTest" test
```

These 19 cases use session-local temporary tables for transaction/state checks. They do not modify the permanent seeded application tables or validate the legacy GUI passwords. Run them against this development database, never an unrelated production database.

Run the unchanged default suite separately:

```powershell
mvn -Dprism.order=sw -Depmt.mysql.integration=false test
```

JavaFX tests need a display (Xvfb on headless Linux). The default `build-and-test` CI job is unchanged and still skips the real MySQL cases.

## Separate MySQL integration CI job

The `mysql-integration` job in [ci.yml](../.github/workflows/ci.yml) runs independently on Ubuntu 24.04 with Temurin Java 17 and Maven dependency caching. It uses this same Compose file and pinned image; Java and Maven remain on the runner host, and no JavaFX GUI is containerized.

Each workflow run/attempt gets its own `epmt-ci-<run-id>-<attempt>` project and fresh database volume. The job generates separate random application/root passwords, masks them before sharing them between steps through `GITHUB_ENV`, and uses a non-root application user. JDBC connects to `localhost:3307`; no repository/production database secrets are needed.

After `docker compose config --quiet` and health-aware startup, the job verifies all seven tables and `lower_case_table_names=1`. Maven selects exactly the three opt-in integration classes shown above, with `-Depmt.mysql.integration=true`. A Surefire XML check requires **7 + 9 + 3 = 19 cases, zero failures, zero errors and zero skips**, and rejects missing or unexpected suites. Compilation, startup, schema or test failures fail the job.

The `mysql-integration-results` artifact retains the Maven console log, Surefire XML files and available failure diagnostics for 14 days. Diagnostics redact the generated passwords and avoid full environment/configuration dumps. Cleanup runs even after failure and uses only this job's unique Compose project; it removes that project's containers/network without volume deletion or global Docker pruning. The disposable GitHub-hosted runner ultimately discards its own volume.

Report the jobs separately: the default suite has its expected MySQL skips, while this job must execute all 19 database cases. Local validation is not evidence of a successful hosted CI run; that requires publishing the reviewed workflow and inspecting its actual Actions run.

If Docker cannot start, report that limitation rather than treating syntax validation as a running database. Check port conflicts, Docker Desktop Linux-container mode and access to the repository bind mount. Do not publish credentials or full environment dumps while troubleshooting.

This increment demonstrates the course's Image/Container/Registry, Compose, external configuration, persistent volumes and health-check concepts (Architecture/Web Services PDF pages 27 and 30–32). It adds one database service to the existing desktop architecture.
