# C4 level 1: system context

The system of interest is the JavaFX desktop software. MySQL is shown as its required external data system: external to the desktop runtime, not a new third-party business service. The team owns the application schema.

```mermaid
flowchart LR
    Admin["Administrator<br/>Person"]
    Employee["Employee<br/>Person"]
    System["JavaFX Project Management System<br/>Desktop software"]
    Database[("MySQL: epmtdb<br/>External persistence dependency")]
    Admin -->|"Sign in; manage projects, tasks, clients and employees"| System
    Employee -->|"Sign in; view assigned projects and tasks"| System
    System -->|"Read and persist application and account data"| Database
```

[Main](../../src/App/Main.java) loads the [login FXML](../../src/App/presentation/views/loginpage.fxml). [LoginController](../../src/App/presentation/controllers/LoginController.java) selects the administrator or employee dashboard after authentication. Role-sensitive summaries are coordinated by [ProjectManagementFacade](../../src/App/services/ProjectManagementFacade.java).

Availability depends on MySQL; there is no offline synchronization, browser frontend, payment system or cloud API in this repository. The [container view](c4-container.md) explains JDBC/deployment and the [quality table](quality-attributes.md) records security and availability limits.
