# ADR-002: repository contracts, injection and a Facade

**Status:** Accepted

**Recorded:** 6 December 2026 (retrospective)

## Context and problem

FXML controllers previously mixed UI behavior, SQL and multi-repository coordination. Task mutations also need a persisted project/name scope. Tests must exercise decisions without requiring MySQL for every case.

## Decision

Use four repository interfaces with MySQL implementations, pass dependencies through constructors/setters, and use ProjectManagementFacade for selected coordination. Keep transactions in the owning repository: project plus task batch creation uses one connection in `addWithTasks`; assignment uses scoped locking/typed outcomes. Publish events only after successful repository results.

## Alternatives considered

- SQL directly in every controller: minimal indirection but repeats persistence/error handling.
- One generic DAO or a Facade wrapping every call: less explicit contracts or an oversized service; direct contract use remains appropriate for simple task/client/employee operations.
- Add an ORM/DI framework: more configuration and migration cost than this increment justifies.

## Consequences and trade-offs

Interface injection enables fakes/stubs/mocks and hides SQL details from many callers. It adds types and wiring; records/contracts still reflect schema needs. The Facade depends on the global in-process Subject for notifications. Default constructors create concrete MySQL repositories, AuthenticationRepository remains concrete, and secondary screens retain direct JDBC. This is partial DIP/SRP improvement, not perfect isolation.

## Code evidence and known limitations

[ProjectRepository](../../../src/App/dao/repositories/ProjectRepository.java), [TaskRepository](../../../src/App/dao/repositories/TaskRepository.java), [Facade](../../../src/App/services/ProjectManagementFacade.java), [MySqlProjectRepository](../../../src/App/dao/repositories/mysql/MySqlProjectRepository.java) and [MySqlTaskRepository](../../../src/App/dao/repositories/mysql/MySqlTaskRepository.java) implement the boundary. [Mockito write tests](../../../src/test/java/App/services/ProjectManagementFacadeMockitoWriteTest.java) check delegation and notification order. Existing schema identity/uniqueness constraints remain insufficient for concurrent writers; atomicity tests do not prove global uniqueness. See [scenarios](../views-and-scenarios.md) for UI versus service-only paths.
