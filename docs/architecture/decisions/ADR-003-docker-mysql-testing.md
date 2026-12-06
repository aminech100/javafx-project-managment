# ADR-003: containerize MySQL for development and CI

**Status:** Accepted

**Recorded:** 6 December 2026 (D-1/D-2 branch decision)

## Context and problem

Developer-installed MySQL versions, credentials and schema state differ. The default CI suite intentionally skips 19 real database cases. JavaFX needs a host display/runtime; there is no requirement to package its GUI as a container.

## Decision

Use the existing Compose file and pinned official MySQL image for local development and a separate integration CI job. Keep Java/Maven on the host. Initialize an empty named volume from the read-only dump, use external credentials and localhost-only publishing, and check a real query before tests. CI generates masked temporary credentials, scopes resources by run/attempt, verifies the seven-table schema and requires all 19 cases without skips.

## Alternatives considered

- Depend on a developer/external database: less container setup, but unsafe data coupling and inconsistent environments.
- Use only mocked JDBC: fast isolation, but no proof of real transaction behavior.
- Containerize JavaFX or add Kubernetes/microservices: display/orchestration complexity unrelated to validating JDBC persistence.

## Consequences and trade-offs

The same database configuration is reusable locally and in CI, with isolated test infrastructure. Docker availability, image downloads and startup are additional dependencies. Local volumes deliberately retain data; initialization/password changes do not rerun on existing volumes. CI removes only its own containers/network and leaves volume disposal to its ephemeral runner. This is not production deployment or a microservices migration.

## Code evidence and known limitations

[Compose](../../../compose.yaml), [SQL dump](../../../epmtdb.sql), [workflow](../../../.github/workflows/ci.yml) and [integration tests](../../../src/test/java/App/dao/repositories/mysql) define the implementation; [Docker guide](../../docker.md) contains commands. Local D-1/D-2 verification passed the same 19 cases; the new Docker-backed job has **not executed on GitHub**. Legacy demonstration credentials/plaintext GUI storage remain, and GUI login against the Docker database is untested. [Quality evidence](../quality-attributes.md) keeps hosted and local results separate.
