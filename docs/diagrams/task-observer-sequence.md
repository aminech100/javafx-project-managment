# Sequence Diagram — Task Creation & Observer UI Notification

Shows the end-to-end flow when a task is added (or assigned via `ProjectManagementFacade`) and how `ProjectSubject` isolates subscriber faults and dispatches `TableView` refreshes onto the JavaFX Application Thread only for views displaying the matching project.

```mermaid
sequenceDiagram
    actor Admin
    participant AddCtrl as AddtaskController
    participant Repo as TaskRepository
    participant Notif as TaskNotifications
    participant Subject as ProjectSubject
    participant Faulty as FaultyObserver
    participant Detail as ProjectDetailController

    Admin->>AddCtrl: Submit new task (projectId = 11)
    AddCtrl->>Repo: add(NewTask projectId 11)
    Repo-->>AddCtrl: CreateResult.CREATED
    AddCtrl->>Notif: publish("TASK_ADDED", newTask)
    Notif->>Subject: notifyObservers("TASK_ADDED", newTask)

    Note over Subject: Copies synchronized snapshot of observers

    Subject->>Faulty: update("TASK_ADDED", newTask)
    Faulty--x Subject: throws RuntimeException
    Note over Subject: Catches and logs WARNING (fault isolation)

    Subject->>Detail: update("TASK_ADDED", newTask)
    alt persistedProjectId == 11 and not disposed
        Note over Detail: Dispatches via Platform.runLater if off FX thread
        Detail->>Repo: findByProjectId(11)
        Repo-->>Detail: Updated list of Tasks
        Detail->>Detail: tableview.getItems().setAll(tasks)
    else Different projectId or disposed
        Note over Detail: Event ignored (no DB reload)
    end
```
