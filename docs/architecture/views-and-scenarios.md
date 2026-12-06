# 4+1 views and scenarios

## Logical view

The [component view](c4-component.md) groups domain values/rules, application coordination and persistence. `ProjectItem` supports Composite Project/Task objects, Task.Builder constructs tasks, and TaskState variants implement lifecycle behavior. The Facade uses four repository contracts, while the Observer and chart Adapter support UI collaboration. The [seven-pattern diagram](../diagrams/gof-patterns.md) contains class-level detail.

The in-memory Composite is not automatically a persisted aggregate: the database repositories also use typed records, and `Project` is a name/date view model with optional children. `Task.getDuration()` parses integer-only duration strings. Invalid or legacy values such as `'8 Jours'` return `0` rather than being converted to a numeric duration. `Task.getProgress()` parses numeric values with an optional percentage sign. State lifecycle operations validate percentages. The Composite labels duration as hours, while task-entry persistence uses inclusive days; the unit and format mismatch remains unresolved.

## Development view

| Area | Actual organization |
| --- | --- |
| Entry/presentation | [Main](../../src/App/Main.java), dashboard classes in `App`, controllers in `App.presentation.controllers`, and [FXML/resources](../../src/App/presentation/views) |
| Coordination/domain | [App.services](../../src/App/services), [App.dao.entities](../../src/App/dao/entities), [App.models.composite](../../src/App/models/composite), and [App.patterns](../../src/App/patterns) |
| Persistence | [Repository contracts](../../src/App/dao/repositories), [MySQL implementations](../../src/App/dao/repositories/mysql), authentication helper and connection manager |
| Build/tests | [pom.xml](../../pom.xml) uses Java 17, production root `src` excluding `test/**`, test root `src/test/java`, test-scoped JUnit/Mockito, and Surefire. [Tests](../../src/test/java/App) mirror packages. These are package boundaries, not separate Maven modules or a JPMS module graph. |

## Process view

JavaFX input handlers normally run on the JavaFX Application Thread. Login, Facade and repository calls shown here are synchronous; there is no general background JDBC executor. Database access from handlers or table refresh can therefore block the UI.

[ProjectSubject.notifyObservers](../../src/App/patterns/observer/ProjectSubject.java) snapshots subscribers under a lock, then invokes callbacks outside that lock on the publisher's thread. It isolates subscriber `RuntimeException`; it provides no durable delivery, replay or cross-JVM notification.

[ProjectDetailController.update](../../src/App/presentation/controllers/ProjectDetailController.java) refreshes directly on the FX thread or queues `Platform.runLater` from another thread. This dispatch makes widget access thread-correct; it does **not** make the queued JDBC read nonblocking. Project IDs are checked for `NewTask`, `TaskAssignment` and integer payloads, but legacy `Task` payloads lack project identity and can refresh other active project views. `dispose()` detaches the subscriber during navigation/window lifecycle; self-publication is guarded to avoid redundant local refresh.

Maven/Surefire runs tests in a test JVM; [JavaFxTestSupport](../../src/test/java/App/presentation/controllers/JavaFxTestSupport.java) starts the toolkit and schedules UI assertions. The separate JDBC integration job needs MySQL but does not select UI tests. No message broker or independently deployed business process is implied by Observer events.

## Physical view

| Deployment | Processes and storage | Evidence/status |
| --- | --- | --- |
| Local desktop | Host JVM runs JavaFX; JDBC connects to a MySQL server | [Host configuration](../../README.md#3-database--launch-configuration); GUI login against the Docker seed data remains untested |
| Local Docker database | [Compose](../../compose.yaml) runs only MySQL; localhost port 3307, named data volume, read-only first-initialization dump | [Docker guide](../docker.md); local D-1 health/schema/persistence verified |
| Default CI | Ubuntu host runs Java 17/Maven, with Xvfb for JavaFX tests | Existing [develop CI evidence](https://github.com/aminech100/javafx-project-managment/actions/runs/47536983095) |
| Docker-backed CI design | Host Maven test JVM uses a unique Compose MySQL project, masked temporary credentials and an isolated volume; cleanup targets its own containers/network | [mysql-integration job](../../.github/workflows/ci.yml), locally validated in D-2; **not executed on GitHub yet** |

## +1 scenarios

| Scenario | Actual collaboration and outcome | Verification and limit |
| --- | --- | --- |
| Administrator signs in | [LoginController](../../src/App/presentation/controllers/LoginController.java) validates selection/input; [AuthenticationRepository](../../src/App/dao/auth/AuthenticationRepository.java) binds username/password to a fixed-role query, closes resources, then the controller opens the administrator dashboard | [LoginControllerTest](../../src/test/java/App/presentation/controllers/LoginControllerTest.java) and [AuthenticationRepositoryTest](../../src/test/java/App/dao/auth/AuthenticationRepositoryTest.java). Login form FXML is real; authentication/dashboard loading is mocked in navigation tests. No verified live MySQL GUI login. |
| Administrator creates a project with tasks | [ProjectManagementFacade.createProjectWithTasks](../../src/App/services/ProjectManagementFacade.java) delegates the complete batch to [MySqlProjectRepository.addWithTasks](../../src/App/dao/repositories/mysql/MySqlProjectRepository.java), which uses one connection/transaction, commits the batch or rolls back, then permits notifications | [MySqlProjectCreationIntegrationTest](../../src/test/java/App/dao/repositories/mysql/MySqlProjectCreationIntegrationTest.java) proves transaction cases. Current ProjectDetailController submits `List.of()` initially; [AddtaskController](../../src/App/presentation/controllers/AddtaskController.java) adds tasks separately through TaskRepository. Do not claim a GUI batch-creation wizard. |
| Administrator assigns a task | Facade checks `ADMIN_AUTH`; [TaskRepository.assignEmployee](../../src/App/dao/repositories/TaskRepository.java) returns typed outcomes; [MySqlTaskRepository](../../src/App/dao/repositories/mysql/MySqlTaskRepository.java) locks/scopes the project/name match, validates employee and commits before `TASK_ASSIGNED` publication | [Facade Mockito write tests](../../src/test/java/App/services/ProjectManagementFacadeMockitoWriteTest.java) and [MySqlTaskAssignmentIntegrationTest](../../src/test/java/App/dao/repositories/mysql/MySqlTaskAssignmentIntegrationTest.java). This is a tested service-level capability; no current Java UI caller of `assignTaskToEmployee` was found. |
| Observer refreshes a project task table | AddtaskController publishes `TASK_ADDED` after success through TaskNotifications; ProjectSubject calls ProjectDetailController.update; the subscriber checks project/lifecycle and reloads through TaskRepository on the FX thread | [ProjectDetailObserverUiTest](../../src/test/java/App/presentation/controllers/ProjectDetailObserverUiTest.java) covers matching/other projects, background dispatch and disposal. [TaskObserverIntegrationTest](../../src/test/java/App/presentation/controllers/TaskObserverIntegrationTest.java) checks publication/persistence behavior. Legacy unscoped Task payloads remain a limitation. |
| CI executes real MySQL cases | The configured job generates credentials, starts health-checked Compose MySQL, verifies seven tables/case mode, runs exactly three classes, checks XML counts and uploads reports before its workflow finishes | [Workflow](../../.github/workflows/ci.yml) and [Docker instructions](../docker.md#separate-mysql-integration-ci-job). D-2's commands passed locally for 19 cases; hosted execution is still pending. |

Repository identity checks do not replace database uniqueness constraints: `project_task.id` represents the project, and mutations use project ID plus task name. Concurrent identity allocation/duplicates remain schema limitations, not properties proved by the transaction tests.
