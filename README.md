# JavaFX Project Management System — Refactored

A desktop Project Management System built with **Java 17**, **JavaFX 17**, **JFoenix 9**, and **MySQL (JDBC)**, refactored for the **Software Engineering** course at **UM6P – College of Computing** (Prof. Fahd Kalloubi).

- **Team:** Aymane Raiss & Amine Chrif
- **Baseline:** Forked from `no-aya/javafx-project-managment` (commit `dd34fd7`)

---

## 1. Overview

The application supports two user roles (**Admin** and **Employee**) to manage:
- **Projects** (creation, timeline, client assignment, Gantt visualization)
- **Tasks** (creation, inline progress editing and deletion in the JavaFX workflows)
- **Clients** and **Employees**

Task assignment is implemented and tested at the service/repository level; no JavaFX caller is currently verified. State lifecycle transitions exist in the domain model and do not imply automatic persistence or complete UI integration.

The refactoring focused on eliminating legacy technical debt (raw JDBC inside controllers, 8-parameter telescoping constructor, JavaFX property coupling in domain entities, missing test suite) by introducing **Maven**, **Repository abstractions (DIP)**, **seven Gang of Four (GoF) design patterns**, and **automated JUnit 5 + Mockito tests**.

---

## 2. Requirements

- **JDK 17** (tested with Oracle JDK 17 on macOS / Linux)
- **Maven 3.8+** (or IntelliJ IDEA bundled Maven)
- **MySQL 8.x** (optional for running unit tests; required for running the desktop app or opt-in MySQL integration tests)

Dependencies managed via `pom.xml`:
- OpenJFX `17.0.10` (`javafx-controls`, `javafx-fxml`)
- JFoenix `9.0.10`
- MySQL Connector/J `8.0.33`
- JUnit Jupiter `5.10.2`
- Mockito JUnit Jupiter `5.23.0`

---

## 3. Database & Launch Configuration

### Externalized MySQL Configuration (`SingletonConnexionDB`)
Database connection parameters are externalized via environment variables (no hardcoded credentials required):

| Environment Variable | Default (local dev) | Description |
| :--- | :--- | :--- |
| `EPMT_MYSQL_URL` | `jdbc:mysql://localhost:3306/epmtdb?connectTimeout=3000&socketTimeout=5000` | JDBC connection URL |
| `EPMT_MYSQL_USER` | `root` | MySQL username |
| `EPMT_MYSQL_PASSWORD` | `""` (empty) | MySQL password |

1. Create a MySQL database named `epmtdb` and import the schema (`PROJECT_INFO`, `PROJECT_TASK`, `CLIENT`, `EMPLOYEE`, `ADMIN`, `ADMIN_AUTH`, `EMPLOYEE_AUTH`).
2. Export your local values before launching:
   ```bash
   export EPMT_MYSQL_URL="jdbc:mysql://localhost:3306/epmtdb?connectTimeout=3000&socketTimeout=5000"
   export EPMT_MYSQL_USER="your_user"
   export EPMT_MYSQL_PASSWORD="your_password"
   ```
   If the database is unreachable, `SingletonConnexionDB` fails safely with a generic `IllegalStateException` without exposing credentials or connection strings.

### Optional local MySQL with Docker Compose

Keep JavaFX on the host and run the database with the pinned MySQL 8.4 LTS image. Copy `.env.example` to `.env`, replace both password placeholders, then run `docker compose config --quiet` and `docker compose up -d --wait --wait-timeout 240`. Export the same application credentials as `EPMT_MYSQL_USER` / `EPMT_MYSQL_PASSWORD`, and set `EPMT_MYSQL_URL` to `jdbc:mysql://localhost:3307/epmtdb?connectTimeout=3000&socketTimeout=5000` (adjust the host port if changed).

The SQL dump imports only on first initialization of the persistent volume. Its legacy login credentials are local demonstration data. See [Docker setup, persistence and integration tests](docs/docker.md) for full instructions; Compose does not export `.env` values into the host Java process.

### Running the Application (Java 17 + JavaFX + JFoenix)
Because JFoenix 9 uses reflection on JavaFX skins under Java 17, compile with Maven and launch with `--add-opens=java.base/java.lang.reflect=ALL-UNNAMED`:

```bash
mvn clean compile
```
Then run `App.Main` with Java 17 and `--add-opens=java.base/java.lang.reflect=ALL-UNNAMED` (for example from IntelliJ IDEA's Run configuration using the Maven module classpath).

---

## 4. Running the Test Suite & CI

### Local Maven Tests
Run the full unit, Mockito, and JavaFX controller test suite (without requiring a local MySQL server):

```bash
mvn -Dprism.order=sw -Depmt.mysql.integration=false clean test
```

Run Amine's focused pattern tests:

```bash
mvn test -Dtest=TaskBuilderTest,TaskLeafMetricsTest,ProjectCompositeTest,ProjectSubjectTest,ProjectDetailObserverUiTest,FacadeGanttDataAdapterTest
```

### Continuous Integration (GitHub Actions)
Every push and pull request targeting `develop` automatically runs [`.github/workflows/ci.yml`](.github/workflows/ci.yml) on `ubuntu-24.04` with **Temurin JDK 17**, **Xvfb** (virtual display for JavaFX UI tests), `-Dprism.order=sw -Depmt.mysql.integration=false clean test`, and uploads `maven-test.log` + `target/surefire-reports/` as workflow artifacts.

A separate `mysql-integration` job uses Docker Compose, temporary masked credentials and a fresh MySQL database to execute the 19 opt-in cases. It verifies health/schema initialization, rejects skipped or missing cases, uploads `mysql-integration-results`, and cleans up only its own Compose project. See [Docker integration CI](docs/docker.md#separate-mysql-integration-ci-job). Report its results separately from the default suite.

> **Note on opt-in MySQL integration tests:** `MySqlProjectCreationIntegrationTest`, `MySqlTaskAssignmentIntegrationTest`, and `MySqlTaskStateIntegrationTest` are explicitly skipped when `-Depmt.mysql.integration=false` (default when no local test DB is configured).

---

## 5. Architecture & Seven GoF Design Patterns

Read the [architecture guide](docs/architecture/README.md) for C4 views, 4+1 scenarios, quality evidence and ADRs, including the distinction between locally validated Docker tests and pending hosted integration CI.

Diagrams are maintained in [`docs/diagrams/`](docs/diagrams/):
- [Layered Architecture Diagram](docs/diagrams/architecture.md)
- [GoF Design Patterns Class Diagram](docs/diagrams/gof-patterns.md)
- [Task Update & Observer Notification Sequence Diagram](docs/diagrams/task-observer-sequence.md)

| Category | Pattern | Participant Files | Purpose |
| :--- | :--- | :--- | :--- |
| **Creational** | **Singleton** | `src/App/dao/SingletonConnexionDB.java` | Single synchronized access point to database connections. |
| **Creational** | **Builder** | `src/App/dao/entities/Task.java` (`Task.Builder`) | Replaces the legacy 8-`String` telescoping constructor with fluent, validated construction. |
| **Structural** | **Composite** | `src/App/models/composite/ProjectItem.java`, `src/App/dao/entities/Task.java`, `src/App/dao/entities/Project.java` | Uniform recursive duration (sum) and progress (average) across projects, sub-projects, and tasks. |
| **Structural** | **Facade** | `src/App/services/ProjectManagementFacade.java` | Unified entry point for multi-repository dashboard loading, atomic project+task creation, and task assignment. |
| **Structural** | **Adapter** | `src/App/patterns/adapter/GanttChartDataSource.java`, `FacadeGanttDataAdapter.java`, `ProjectDetailController.java` | Object Adapter converting `ProjectManagementFacade.GanttData` (`LocalDate` + raw colors) into the `GanttChartDataSource` target interface expected by the JavaFX Gantt chart. |
| **Behavioral** | **Observer** | `src/App/patterns/observer/Observer.java`, `Subject.java`, `ProjectSubject.java`, `src/App/presentation/controllers/ProjectDetailController.java` | Decoupled event notifications (`TASK_ADDED`, `TASK_UPDATED`, `TASK_DELETED`, `TASK_ASSIGNED`) with fault isolation, FX-thread UI refresh, and view lifecycle cleanup. |
| **Behavioral** | **State** | `src/App/patterns/state/TaskState.java`, `PendingState.java`, `InProgressState.java`, `CompletedState.java`, `src/App/dao/entities/Task.java` | Replaces string-based status branching with explicit lifecycle state transitions (`next()`, `cancel()`). |

---

## 6. Known Limitations & Remaining Technical Debt

To keep documentation accurate to the actual codebase:
- **Remaining direct JDBC calls:** `ProjectDetailController`, `AddtaskController`, `AllClientController`, `AllEmployeeController`, `AddClientController`, `AddEmployeeController`, `ProjectSummaryController`, and `LoginController` (via `AuthenticationRepository`) now use parameterized repositories/Facade. Only a few secondary screens (`AdminProfile`, `EmployeeProfile`, `GanttChart`, and `IntroPageAdmin.getAdminName` / `IntroPageEmployee.getEmployeeName`) still execute direct JDBC queries.
- **Desktop architecture (no REST API):** This is a local JavaFX + JDBC desktop monolith; a web REST API was intentionally not introduced.
- **Gantt chart rendering:** Data conversion (`LocalDate`, hex color formatting, `XYChart.Series` creation) is now encapsulated behind the `GanttChartDataSource` Object Adapter; axis styling and scene creation remain in `ProjectDetailController.showGanttChart()`.
