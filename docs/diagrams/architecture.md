# Architecture Diagram (Layered Modular Monolith)

This diagram reflects the **actual** dependencies in the refactored codebase, including both the clean layered path (Controllers -> Facade -> Repository Interfaces -> MySQL Repositories) and the remaining legacy direct-JDBC paths on secondary screens.

See the [C4 component view and source map](../architecture/c4-component.md) for code links, runtime boundaries and remaining exceptions.

```mermaid
flowchart TB
    subgraph Presentation["Presentation Layer - JavaFX Controllers and Views"]
        IntroAdmin["IntroPageAdmin"]
        IntroEmp["IntroPageEmployee"]
        ProjDetail["ProjectDetailController - Observer"]
        ProjSummary["ProjectSummaryController"]
        AddTask["AddtaskController"]
        OtherCtrl["Client and Employee Controllers"]
        LoginCtrl["LoginController"]
        LegacyScreens["Secondary Legacy Screens - AdminProfile, EmployeeProfile, GanttChart"]
    end

    subgraph Service["Application Service Layer - Facade, Adapter, Events"]
        Facade["ProjectManagementFacade - GoF Facade"]
        Adapter["FacadeGanttDataAdapter - GoF Adapter"]
        Subject["ProjectSubject - GoF Observer and Singleton"]
        Notif["TaskNotifications"]
    end

    subgraph Domain["Domain Model Layer - Pure POJOs and GoF Patterns"]
        ProjItem["ProjectItem - Composite Component"]
        Project["Project - Composite"]
        Task["Task and Task.Builder - Leaf and Builder"]
        State["TaskState - Pending, InProgress, Completed"]
        ClientEmp["Client and Employee POJOs"]
    end

    subgraph DataAbs["Data Access Abstractions - DIP Interfaces"]
        ProjRepo["ProjectRepository"]
        TaskRepo["TaskRepository"]
        ClientRepo["ClientRepository"]
        EmpRepo["EmployeeRepository"]
    end

    subgraph DataImpl["Data Access Implementations - MySQL and JDBC"]
        MySqlProj["MySqlProjectRepository"]
        MySqlTask["MySqlTaskRepository"]
        MySqlClient["MySqlClientRepository"]
        MySqlEmp["MySqlEmployeeRepository"]
        AuthRepo["AuthenticationRepository - Parameterized SQL"]
        Conn["SingletonConnexionDB - GoF Singleton, EPMT_MYSQL"]
    end

    DB[("MySQL Database - epmtdb")]

    IntroAdmin --> Facade
    IntroEmp --> Facade
    ProjDetail --> Facade
    ProjDetail --> Adapter
    %% Adapter wraps returned GanttData; it does not call the Facade.
    ProjSummary --> Facade
    AddTask --> Facade
    AddTask --> TaskRepo
    ProjDetail --> TaskRepo
    OtherCtrl --> ClientRepo
    OtherCtrl --> EmpRepo
    LoginCtrl --> AuthRepo
    AuthRepo --> Conn

    ProjDetail --> Notif
    AddTask --> Notif
    Notif --> Subject
    Facade --> Subject
    Subject -.->|"update(eventType, data)"| ProjDetail

    Facade --> ProjRepo
    Facade --> TaskRepo
    Facade --> ClientRepo
    Facade --> EmpRepo

    Project -.->|"implements"| ProjItem
    Task -.->|"implements"| ProjItem
    Task --> State

    MySqlProj -.->|"implements"| ProjRepo
    MySqlTask -.->|"implements"| TaskRepo
    MySqlClient -.->|"implements"| ClientRepo
    MySqlEmp -.->|"implements"| EmpRepo

    MySqlProj --> Conn
    MySqlTask --> Conn
    MySqlClient --> Conn
    MySqlEmp --> Conn

    LegacyScreens -.->|"direct JDBC legacy"| Conn
    IntroAdmin -.->|"getAdminName legacy JDBC"| Conn
    IntroEmp -.->|"getEmployeeName legacy JDBC"| Conn

    Conn --> DB
```
