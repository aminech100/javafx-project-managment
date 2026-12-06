# Architecture guide

This guide describes the repository at `cc2a9e063ef6003565c5783407505c68133747b8` on 6 December 2026. The Java sources match merged develop `4a6d868`; D-1/D-2 add local Docker configuration and an integration CI job on this branch. The new Docker-backed job has **not run on GitHub**.

## Views and decisions

| Question | Read |
| --- | --- |
| Who uses the system? | [C4 context](c4-context.md) |
| What runs and where is data stored? | [C4 containers](c4-container.md) |
| Which Java components collaborate? | [C4 components and source links](c4-component.md) |
| How do code, threads, deployment and use cases fit together? | [4+1 views and scenarios](views-and-scenarios.md) |
| What quality evidence exists, and what is unmeasured? | [Drivers, attributes and evidence](quality-attributes.md) |
| Why retain one desktop application? | [ADR-001](decisions/ADR-001-modular-monolith.md) |
| Why interfaces and a Facade? | [ADR-002](decisions/ADR-002-repository-and-facade.md) |
| Why containerize only MySQL? | [ADR-003](decisions/ADR-003-docker-mysql-testing.md) |

The three C4 views use ordinary Mermaid flowcharts supported by GitHub. C4 levels describe scope; they do not imply that every C4 container is a Docker container. The existing [architecture diagram](../diagrams/architecture.md), [seven GoF patterns](../diagrams/gof-patterns.md) and [Observer sequence](../diagrams/task-observer-sequence.md) provide complementary design detail.

## Architectural classification

| Style/concept | What actually applies here | Boundary or trade-off |
| --- | --- | --- |
| Modular monolith | One JavaFX application with presentation, services, domain and persistence packages | Package organization, not enforced Java modules or independently deployed services |
| Layered | Controllers use a Facade and repository contracts for selected operations | Some controllers call contracts directly; legacy screens still execute JDBC |
| MVC-inspired presentation | FXML defines views, controllers handle input, POJOs represent data/rules | Controllers also load FXML, navigate and update widgets; this is not textbook MVC |
| Repository abstraction | Four typed data-access interfaces separate callers from MySQL implementations | Not the lecture's shared-data Repository style, in which components communicate only through a central store; this app also makes direct calls and sends events |
| In-process publish/subscribe | `ProjectSubject` calls subscribers synchronously | Only off-FX UI refresh is queued with `Platform.runLater`; no broker, durable queue or cross-process delivery |
| Client-server | The desktop client accesses MySQL using JDBC | Direct database credentials/schema knowledge remain on the client |
| Hexagonal/Clean influences | Injected repository contracts and the Gantt Adapter separate some dependencies | Authentication is a concrete helper; default wiring creates MySQL classes, and legacy JDBC remains. No claim of strict Clean Architecture or complete SOLID compliance |

Pipe-and-filter is not central: users interact with stateful screens rather than a stream of independent transformations. The Gantt conversion alone does not make the application a pipeline architecture. REST/FastAPI would add a new HTTP/authentication boundary; microservices would add network and transaction coordination without a demonstrated independent-deployment need. Kubernetes is disproportionate to one local desktop client and its development database. See the ADRs for alternatives and consequences.

The seven GoF pattern types remain **Singleton, Builder, Composite, Facade, Observer, State and Adapter**. Repository abstractions, dependency injection, Docker and Mockito are not extra GoF patterns.

This organization follows Prof. Fahd Kalloubi's Software Architecture & Web Services lecture: C4 (PDF page 7), four drivers (8), 4+1 (9), architectural styles (12–24), and Docker/Compose practices (27, 30–32). ADRs retrospectively record implemented choices; “Accepted” does not imply that the branch's new CI job has hosted execution evidence.
