# AM-1 — TDD Evidence (Red -> Green -> Refactor)

**Branch:** `final/amine-observer-design`  
**Base SHA (`origin/develop`):** `2cdc134`  
**RED Commit SHA:** `1d82b50` (`test(observer): add failing test for subscriber fault isolation (TDD red)`)

## 1. Objective
Ensure that in `App.patterns.observer.ProjectSubject`, a subscriber throwing a `RuntimeException` during `notifyObservers(...)` is logged and isolated so that:
1. Subsequent healthy subscribers still receive the event and payload.
2. Iterating over a synchronized snapshot prevents `ConcurrentModificationException` if an observer detaches itself during a callback.

## 2. RED Step (Commit `1d82b50`)
Command:
```bash
mvn -o test -Dtest=ProjectSubjectTest
```
Observed failure before modifying `ProjectSubject`:
```text
[INFO] Running App.patterns.observer.ProjectSubjectTest
[ERROR] Tests run: 9, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 0.031 s <<< FAILURE! -- in App.patterns.observer.ProjectSubjectTest
[ERROR] App.patterns.observer.ProjectSubjectTest.throwingSubscriberDoesNotBlockHealthySubscribers -- Time elapsed: 0.005 s <<< FAILURE!
org.opentest4j.AssertionFailedError: Unexpected exception thrown: java.lang.IllegalStateException: Simulated subscriber crash
    at App.patterns.observer.ProjectSubjectTest.throwingSubscriberDoesNotBlockHealthySubscribers(ProjectSubjectTest.java:156)
Caused by: java.lang.IllegalStateException: Simulated subscriber crash
    at App.patterns.observer.ProjectSubject.notifyObservers(ProjectSubject.java:38)
[INFO] BUILD FAILURE
```

## 3. GREEN Step (`ProjectSubject.java`)
Minimal change in `src/App/patterns/observer/ProjectSubject.java`:
- Snapshot `observers` under `synchronized (this)` before iterating.
- Wrap `observer.update(eventType, data)` in `try / catch (RuntimeException failure)` and log with `java.util.logging.Logger` (`Level.WARNING`).

Command:
```bash
mvn -o test -Dtest=ProjectSubjectTest,TaskObserverIntegrationTest
```
Observed result:
```text
[INFO] Running App.patterns.observer.ProjectSubjectTest
WARNING: Observer failed while handling event TASK_UPDATED
[INFO] Tests run: 9, Failures: 0, Errors: 0, Skipped: 0 -- in App.patterns.observer.ProjectSubjectTest
[INFO] Running App.presentation.controllers.TaskObserverIntegrationTest
[INFO] Tests run: 10, Failures: 0, Errors: 0, Skipped: 0 -- in App.presentation.controllers.TaskObserverIntegrationTest
[INFO] Results:
[INFO] Tests run: 19, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```
