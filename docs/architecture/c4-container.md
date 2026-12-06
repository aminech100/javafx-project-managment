# C4 level 2: applications and data stores

There are two relevant C4 containers: the JavaFX desktop application and the MySQL data store. Only MySQL is a Docker container in the development/test setup.

```mermaid
flowchart LR
    subgraph Host["Developer workstation"]
        Desktop["JavaFX desktop application<br/>Java 17, JavaFX 17, JFoenix<br/>Runs on the host"]
        Dump["epmtdb.sql<br/>Read-only initialization source"]
        subgraph Docker["Docker Compose project: epmt-local"]
            DB[("MySQL / epmtdb<br/>epmt-mysql service")]
            Volume[("Named volume<br/>epmt-mysql-data")]
        end
        Desktop -->|"JDBC: localhost:3307 to container:3306"| DB
        Dump -->|"Import only when data volume is empty"| DB
        DB -->|"Durable tables"| Volume
    end
```

The dump and volume are deployment annotations, not extra C4 application containers. [compose.yaml](../../compose.yaml) pins `mysql:8.4.13.1`, publishes only `127.0.0.1:3307` by default, mounts the dump read-only and uses an application-credential `SELECT 1` health check. The project normally prefixes the volume name as `epmt-local_epmt-mysql-data`.

[SingletonConnexionDB](../../src/App/dao/SingletonConnexionDB.java) reads `EPMT_MYSQL_URL`, `EPMT_MYSQL_USER` and `EPMT_MYSQL_PASSWORD` and returns a fresh JDBC connection per call. Its fallback port is **3306**, so the host Java process must explicitly receive the Docker URL using **3307** (or the configured host port). Compose's `.env` does not export values into the host application. The service hostname `epmt-mysql` is not the host desktop's JDBC address.

For CI, the [workflow](../../.github/workflows/ci.yml) defines a separate host Maven/Surefire process and a run-specific Compose MySQL project on an Ubuntu runner. It uses the same schema/image, temporary credentials and a fresh volume. This job is locally validated but has **no GitHub execution yet**. See [physical/process views](views-and-scenarios.md) and [Docker instructions](../docker.md) for lifecycle and configuration. Neither JavaFX nor the application services become Docker-hosted REST services.
