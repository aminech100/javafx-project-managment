# AM-4 — Design Metrics (Before/After) & Honest SOLID Evaluation

## 1. Measurement Methodology
All metrics below were measured directly from the repository by comparing:
- **Before (Legacy Baseline):** commit `dd34fd7` (`no-aya/javafx-project-managment` initial fork)
- **After (Refactored):** branch `final/amine-observer-design` (includes Sprints 1–4 + AM-1/AM-2)

**Declared definitions (computed with a deterministic Python AST/regex script on Java source files):**
- **SLOC:** Non-empty, non-comment source lines of code.
- **Methods:** Declared constructors and methods (`public`/`private`/`protected`).
- **WMC (Weighted Methods per Class — McCabe approximation):** `methods + decision_points`, where decision points count `if`, `else if`, `for`, `while`, `case`, `catch`, `?:`, `&&`, `||`.
- **Direct JDBC references:** Occurrences of `createStatement`, `prepareStatement`, `executeQuery`, `executeUpdate`, `DriverManager`, `ResultSet`.
- **UI/Framework Coupling (Entities):** Count of `javafx.*` imports inside domain entities (`App.dao.entities.*`).

---

## 2. Measured Before vs. After Results

| Class | Metric | Before (`dd34fd7`) | After (`final/amine-observer-design`) | Interpretation |
| :--- | :--- | :---: | :---: | :--- |
| **`ProjectDetailController`** | Direct JDBC references | **24** | **0** | **-100 %** raw SQL/JDBC coupling eliminated (delegated to `ProjectManagementFacade` & `TaskRepository`). |
| | SLOC / Methods / WMC | 550 / 41 / 80 | 651 / 49 / 135 | **Honest trade-off:** WMC increased due to defensive validation, mode guards, and Observer lifecycle handling; Gantt chart construction still lives in this controller. |
| **`IntroPageAdmin`** | Direct JDBC references | **13** | **4** | **-69 %** reduction (dashboard tables moved to `ProjectManagementFacade`; `getAdminName()` still uses legacy JDBC). |
| | SLOC / Methods / WMC | 346 / 18 / 42 | 342 / 16 / 36 | **-14.3 % WMC** reduction. |
| **`Task`** | JavaFX imports | **3** | **0** | **-100 %** UI coupling eliminated — now a pure POJO testable without launching JavaFX. |
| | Constructor parameters | **8** (`String`...) | **1** required (`Task.Builder(name)`) | Eliminated the *Telescoping Constructor* smell. |
| | SLOC / Methods / WMC | 73 / 16 / 16 | 184 / 36 / 56 | **Intentional shift:** moved from an anemic data container to a rich domain entity (Builder + Composite Leaf + State lifecycle), keeping external coupling at 0. |
| **`Project`** | JavaFX imports | **1** | **0** | **-100 %** UI coupling eliminated; now implements `ProjectItem` (Composite) with recursive `getDuration()` and `getProgress()`. |

---

## 3. Honest SOLID Principles Evaluation

| Principle | Concrete Improvements Achieved | Remaining Gaps / Trade-offs |
| :--- | :--- | :--- |
| **S — Single Responsibility (SRP)** | SQL queries and JDBC connection handling were extracted out of controllers (`ProjectDetailController`, `AddtaskController`, `AllClientController`, `AllEmployeeController`, `ProjectSummaryController`) into dedicated `MySql*Repository` classes and `ProjectManagementFacade`. Event broadcasting was extracted into `ProjectSubject` / `TaskNotifications`. | `ProjectDetailController` still coordinates both task table actions and Gantt chart rendering (`showGanttChart`), keeping its WMC elevated. |
| **O — Open / Closed (OCP)** | New `TaskState` implementations can be added without modifying `Task.next()` / `Task.cancel()` delegation. New `ProjectItem` types (e.g., Milestones) can be added to `Project` without changing recursive aggregation loops. New `Observer` views can subscribe to `ProjectSubject` without modifying publishers. | `Task.stateForProgress(String)` still maps persisted progress strings to concrete states (`PendingState`, `InProgressState`, `CompletedState`). |
| **L — Liskov Substitution (LSP)** | `Task` (Leaf) and `Project` (Composite) are fully substitutable through `ProjectItem` (`getTitle`, `getDuration`, `getProgress`, `print`). All `MySql*Repository` classes and in-memory test doubles cleanly substitute for their repository interfaces. | `Task.getProgress()` parses negative/over-100 legacy values as-is to stay compatible with malformed historical DB rows, while State transitions enforce `0..100` bounds. |
| **I — Interface Segregation (ISP)** | Data access is split into 4 focused interfaces (`ClientRepository`, `EmployeeRepository`, `ProjectRepository`, `TaskRepository`) rather than one fat DAO interface. `Observer` (`update`) and `Subject` (`attach`/`detach`/`notifyObservers`) are minimal single-purpose contracts. | `TaskRepository` serves both task CRUD and Gantt read queries (`findGanttTasksByProjectId`). |
| **D — Dependency Inversion (DIP)** | `ProjectManagementFacade` and refactored controllers depend on repository interfaces injected via constructor / setter, and `LoginController` delegates to `AuthenticationRepository`, enabling isolated unit testing with JUnit 5 stubs and Mockito mocks without MySQL. | Secondary screens (`AdminProfile`, `EmployeeProfile`, `GanttChart`, and `IntroPageAdmin.getAdminName` / `IntroPageEmployee.getEmployeeName`) still depend directly on `SingletonConnexionDB`. |
