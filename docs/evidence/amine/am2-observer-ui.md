# AM-2 — Observer UI Refresh & Lifecycle Evidence

**Branch:** `final/amine-observer-design`  
**Modified Production File:** `src/App/presentation/controllers/ProjectDetailController.java`  
**Added Test File:** `src/test/java/App/presentation/controllers/ProjectDetailObserverUiTest.java`

## 1. Behavior Implemented
- **Real UI refresh:** `ProjectDetailController.update(eventType, data)` calls `getTableData()` to reload `tableview` from `TaskRepository` instead of only printing to `System.out`.
- **Project scoping (`isRelevantTaskEvent`):** Matches `persistedProjectId` against `TaskRepository.NewTask.projectId()`, `TaskRepository.TaskAssignment.projectId()`, or `Integer` payloads, preventing unrelated project screens from reloading. Uses `publishingOwnMutation` to avoid redundant self-reload when the controller itself already mutated its own `tableview`.
- **JavaFX Application Thread dispatch:** Checks `Platform.isFxApplicationThread()` and wraps off-thread notifications in `Platform.runLater(...)`.
- **Lifecycle cleanup (`dispose()`):** Calls `ProjectSubject.getInstance().detach(this)` and marks `disposed = true`. Triggered automatically when navigating away (`homeBackBtnAction`, `allproject`, `ProjectDetail`, `showGanttChart`) or when the scene/window is removed or hidden.

## 2. Verified Test Execution
Command:
```bash
mvn -o test -Dtest=ProjectSubjectTest,ProjectDetailObserverUiTest,TaskObserverIntegrationTest,TaskScreensTest,ProjectScreensTest,ProjectNavigationFacadeTest
```
Observed result:
- `ProjectSubjectTest`: **9 / 9 passed**
- `ProjectDetailObserverUiTest`: **4 / 4 passed**
  - `observerRefreshesTableForMatchingProject`
  - `observerIgnoresEventsForOtherProjects`
  - `observerDispatchesBackgroundEventOntoFxThread`
  - `observerDetachesWhenWindowClosesOrDisposes`
- `TaskObserverIntegrationTest`: **10 / 10 passed**
- `TaskScreensTest`: **5 / 5 passed**
- `ProjectScreensTest`: **13 / 13 passed**
- `ProjectNavigationFacadeTest`: **12 / 12 passed**
- **Total:** `Tests run: 53, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS`
