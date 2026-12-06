# C4 level 3: desktop components

Arrows show calls or explicitly labelled runtime dispatch. Dashed legacy arrows expose exceptions to the intended layers; they are not recommended new dependencies.

```mermaid
flowchart TB
    subgraph Desktop["JavaFX application process"]
        Screens["Dashboards and project controllers<br/>IntroPageAdmin / IntroPageEmployee<br/>ProjectSummaryController / ProjectDetailController / AddtaskController"]
        Crud["Client and employee controllers"]
        Login["LoginController"]
        Facade["ProjectManagementFacade"]
        Contracts["Repository interfaces<br/>Project / Task / Client / Employee"]
        Implementations["MySqlProjectRepository / MySqlTaskRepository<br/>MySqlClientRepository / MySqlEmployeeRepository"]
        Auth["AuthenticationRepository"]
        Domain["Domain POJOs and rules<br/>ProjectItem, Project, Task, Client, Employee<br/>Task.Builder and TaskState family"]
        Adapter["GanttChartDataSource<br/>FacadeGanttDataAdapter"]
        Events["TaskNotifications and ProjectSubject"]
        Legacy["Legacy profile and chart code<br/>AdminProfile / EmployeeProfile / GanttChart"]
        JDBC["SingletonConnexionDB and JDBC"]
        Screens -->|"Selected workflows"| Facade
        Screens -->|"Task reads and mutations"| Contracts
        Crud --> Contracts
        Login --> Auth
        Facade --> Contracts
        Contracts -.->|"Runtime dispatch to injected implementation"| Implementations
        Implementations --> JDBC
        Auth --> JDBC
        Implementations -->|"Map rows and typed values"| Domain
        Screens --> Domain
        Screens -->|"Wrap returned GanttData"| Adapter
        Screens -->|"Publish after task persistence"| Events
        Facade -->|"Publish after successful repository result"| Events
        Events -.->|"Synchronous update; off-FX refresh uses runLater"| Screens
        Screens -.->|"Dashboard name queries only: direct JDBC"| JDBC
        Legacy -.->|"Remaining direct JDBC"| JDBC
    end
    DB[("MySQL / epmtdb")]
    JDBC --> DB
```

## Source map and responsibilities

| Component | Implementation and boundary |
| --- | --- |
| Presentation | [IntroPageAdmin](../../src/App/IntroPageAdmin.java), [IntroPageEmployee](../../src/App/IntroPageEmployee.java), [ProjectSummaryController](../../src/App/presentation/controllers/ProjectSummaryController.java), [ProjectDetailController](../../src/App/presentation/controllers/ProjectDetailController.java), [AddtaskController](../../src/App/presentation/controllers/AddtaskController.java), and [FXML views](../../src/App/presentation/views) load views, validate forms and navigate. Client/employee examples: [AllClientController](../../src/App/presentation/controllers/AllClientController.java), [AllEmployeeController](../../src/App/presentation/controllers/AllEmployeeController.java). |
| Application coordination | [ProjectManagementFacade](../../src/App/services/ProjectManagementFacade.java) combines dashboard reads, delegates atomic batch creation, checks administrator role for assignment, and returns Gantt data. Controllers also use contracts directly; not every operation passes through the Facade. |
| Contracts | [ProjectRepository](../../src/App/dao/repositories/ProjectRepository.java), [TaskRepository](../../src/App/dao/repositories/TaskRepository.java), [ClientRepository](../../src/App/dao/repositories/ClientRepository.java), [EmployeeRepository](../../src/App/dao/repositories/EmployeeRepository.java). Default dashboard constructors create MySQL implementations and pass interface references across navigation; tests inject fakes/mocks. |
| Persistence | [MySqlProjectRepository](../../src/App/dao/repositories/mysql/MySqlProjectRepository.java), [MySqlTaskRepository](../../src/App/dao/repositories/mysql/MySqlTaskRepository.java), [MySqlClientRepository](../../src/App/dao/repositories/mysql/MySqlClientRepository.java), [MySqlEmployeeRepository](../../src/App/dao/repositories/mysql/MySqlEmployeeRepository.java) own JDBC queries, mapping and relevant transactions. |
| Authentication/connection | [LoginController](../../src/App/presentation/controllers/LoginController.java) delegates fixed-role parameterized queries to concrete [AuthenticationRepository](../../src/App/dao/auth/AuthenticationRepository.java). Its injected connection supplier uses [SingletonConnexionDB](../../src/App/dao/SingletonConnexionDB.java). No authentication interface or separate auth server exists. |
| Domain | [ProjectItem](../../src/App/models/composite/ProjectItem.java) is implemented by [Project](../../src/App/dao/entities/Project.java) and [Task](../../src/App/dao/entities/Task.java). Project sums duration and averages immediate children's progress; Task provides Builder and State behavior. [Client](../../src/App/dao/entities/Client.java) and [Employee](../../src/App/dao/entities/Employee.java) are POJOs. |
| State rules | [TaskState](../../src/App/patterns/state/TaskState.java), [PendingState](../../src/App/patterns/state/PendingState.java), [InProgressState](../../src/App/patterns/state/InProgressState.java), [CompletedState](../../src/App/patterns/state/CompletedState.java). Task maps stored progress to states; lifecycle calls do not themselves persist changes. |
| UI adaptation | [GanttChartDataSource](../../src/App/patterns/adapter/GanttChartDataSource.java) and [FacadeGanttDataAdapter](../../src/App/patterns/adapter/FacadeGanttDataAdapter.java) adapt a returned `GanttData` value into chart dates/colors/series for [GanttChartController](../../src/App/chart/GanttChartController.java). The Adapter does **not** call the Facade; this boundary deliberately depends on JavaFX types. |
| Events | [TaskNotifications](../../src/App/presentation/controllers/TaskNotifications.java) and [ProjectSubject](../../src/App/patterns/observer/ProjectSubject.java) publish after successful writes. Subject takes a subscriber snapshot and synchronously invokes [Observer](../../src/App/patterns/observer/Observer.java), isolating `RuntimeException` per subscriber. ProjectDetailController dispatches refresh only when needed. |
| Legacy exceptions | [AdminProfile](../../src/App/AdminProfile.java), [EmployeeProfile](../../src/App/EmployeeProfile.java), legacy [GanttChart](../../src/App/chart/GanttChart.java), plus dashboard `getAdminName`/`getEmployeeName`, still execute JDBC directly. The legacy chart class is distinct from the Adapter-based project-detail chart path. |

These are cooperating packages/classes in one process, not independently deployed services. See [scenarios](views-and-scenarios.md) for actual UI versus service-only capabilities and [ADR-002](decisions/ADR-002-repository-and-facade.md) for the remaining coupling.
