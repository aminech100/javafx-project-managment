# GoF Design Patterns Class Diagram

All **seven** Gang of Four design patterns implemented across the project, with exact class and interface names from the source code.

```mermaid
classDiagram
    class SingletonConnexionDB {
        -SingletonConnexionDB instance$
        -SingletonConnexionDB()
        +getInstance()$ SingletonConnexionDB
        +getConnection() Connection
    }

    class ProjectItem {
        <<interface>>
        +getTitle() String
        +getDuration() int
        +getProgress() double
        +print(indent: String) void
    }

    class Project {
        -String projectName
        -String startDate
        -String endDate
        -List~ProjectItem~ items
        +add(item: ProjectItem) void
        +remove(item: ProjectItem) void
        +getItems() List~ProjectItem~
        +getDuration() int
        +getProgress() double
        +print(indent: String) void
    }

    class Task {
        -String taskName
        -String taskTime
        -String taskProgress
        -TaskState state
        -Task(builder: Builder)
        +getDuration() int
        +getProgress() double
        +getStatusName() String
        +next() void
        +cancel() void
    }

    class Builder {
        -String taskName
        -String taskTime
        -String taskProgress
        +Builder(taskName: String)
        +taskTime(time: String) Builder
        +taskProgress(progress: String) Builder
        +build() Task
    }

    class TaskState {
        <<interface>>
        +next(task: Task) void
        +cancel(task: Task) void
        +getStatusName() String
    }

    class PendingState
    class InProgressState
    class CompletedState

    ProjectItem <|.. Project : Composite
    ProjectItem <|.. Task : Leaf
    Project o--> "*" ProjectItem : items
    Task *-- Builder : inner static
    Builder ..> Task : creates
    Task --> TaskState : state
    TaskState <|.. PendingState
    TaskState <|.. InProgressState
    TaskState <|.. CompletedState

    class ProjectManagementFacade {
        -ProjectRepository projects
        -EmployeeRepository employees
        -ClientRepository clients
        -TaskRepository tasks
        +getDashboardOverview() DashboardOverview
        +createProjectWithTasks(project, tasks) CreationResult
        +assignTaskToEmployee(role, projectId, taskName, empId) AssignmentResult
    }

    class Subject {
        <<interface>>
        +attach(observer: Observer) void
        +detach(observer: Observer) void
        +notifyObservers(eventType: String, data: Object) void
    }

    class Observer {
        <<interface>>
        +update(eventType: String, data: Object) void
    }

    class ProjectSubject {
        -ProjectSubject instance$
        -List~Observer~ observers
        +getInstance()$ ProjectSubject
        +attach(observer: Observer) void
        +detach(observer: Observer) void
        +notifyObservers(eventType: String, data: Object) void
    }

    class ProjectDetailController {
        +initialize(url, rb) void
        +update(eventType: String, data: Object) void
        +dispose() void
    }

    Subject <|.. ProjectSubject
    Observer <|.. ProjectDetailController
    ProjectSubject o--> "*" Observer : notifies
    ProjectManagementFacade ..> ProjectSubject : publishes events

    class GanttChartDataSource {
        <<interface>>
        +getLowerBound() Date
        +getUpperBound() Date
        +getCategoryNames() List~String~
        +buildSeries(barLengthCalculator) List~Series~
    }

    class FacadeGanttDataAdapter {
        -GanttData adaptee
        +FacadeGanttDataAdapter(adaptee: GanttData)
        +getLowerBound() Date
        +getUpperBound() Date
        +getCategoryNames() List~String~
        +buildSeries(barLengthCalculator) List~Series~
    }

    GanttChartDataSource <|.. FacadeGanttDataAdapter : Object Adapter
    FacadeGanttDataAdapter o--> GanttData : wraps Adaptee
    ProjectDetailController ..> GanttChartDataSource : Client
```
