# ADR-001: retain a JavaFX modular monolith

**Status:** Accepted

**Recorded:** 6 December 2026 (retrospective)

## Context and problem

A two-student refactoring project must preserve an existing desktop workflow, FXML views and MySQL schema within the university deadline. The main problems are tangled responsibilities and weak testability; no measured need for independently deployed business services exists.

## Decision

Retain one host JavaFX application with package-level presentation, coordination, domain and persistence boundaries, communicating with MySQL over JDBC. “Modular” describes this organization, not multiple deployable services or enforced JPMS/Maven modules.

## Alternatives considered

- Keep all SQL/orchestration in controllers: least immediate change, but harder to isolate and maintain.
- Introduce REST/FastAPI/Spring and microservices: adds an HTTP/authentication boundary, network failure modes and deployment/transaction coordination outside the approved scope.
- Containerize the GUI or add Kubernetes: adds display/runtime or orchestration work without a demonstrated requirement.

## Consequences and trade-offs

One application is easier to build and explain, and existing screens/tests remain reusable. It cannot scale/deploy business functions independently, exposes database access to the desktop client, and still has synchronous JDBC and legacy controller coupling. Package separation alone does not enforce Clean Architecture or complete SOLID compliance.

## Code evidence and known limitations

[Main](../../../src/App/Main.java) loads FXML; [ProjectManagementFacade](../../../src/App/services/ProjectManagementFacade.java) coordinates workflows inside the same JVM. [pom.xml](../../../pom.xml) builds one artifact. [C4 containers](../c4-container.md) show the separate data store. No REST endpoints, message broker, offline mode or performance improvement is asserted; see [quality evidence](../quality-attributes.md).
