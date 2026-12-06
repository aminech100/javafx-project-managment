package App.dao.repositories.mysql;

import App.dao.repositories.TaskRepository.MutationResult;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class MySqlTaskStateIntegrationTest {
    @ParameterizedTest
    @CsvSource({"0%,Pending,1%,InProgress", "75,InProgress,100%,Completed", "100%,Completed,100%,Completed"})
    void mappingAndExplicitPersistencePreserveRawProgress(String raw, String initial,
                                                         String advanced, String result) throws Exception {
        assumeTrue(Boolean.getBoolean("epmt.mysql.integration"), "Opt-in real MySQL test disabled");
        try (var connection = DriverManager.getConnection(System.getenv().getOrDefault("EPMT_MYSQL_URL",
                "jdbc:mysql://localhost:3306/epmtdb?connectTimeout=3000&socketTimeout=5000"),
                System.getenv().getOrDefault("EPMT_MYSQL_USER", "root"),
                System.getenv().getOrDefault("EPMT_MYSQL_PASSWORD", ""))) {
            // Session-local tables shadow permanent tables; no application data is modified.
            try (var sql = connection.createStatement()) {
                sql.executeUpdate("CREATE TEMPORARY TABLE employee (id INT PRIMARY KEY, name VARCHAR(100)) ENGINE=InnoDB");
                sql.executeUpdate("""
                        CREATE TEMPORARY TABLE project_task (
                            id INT, task_name VARCHAR(500), task_time VARCHAR(500),
                            task_start_date DATE, task_end_date DATE, progress VARCHAR(100),
                            color VARCHAR(100), dependency VARCHAR(100), assigned INT
                        ) ENGINE=InnoDB
                        """);
                sql.executeUpdate("INSERT INTO employee VALUES (12, 'Employee')");
            }
            try (var insert = connection.prepareStatement("INSERT INTO project_task VALUES (11, 'Task', '8', '2026-12-01', '2026-12-01', ?, 'blue', '', 12)")) {
                insert.setString(1, raw);
                insert.executeUpdate();
            }
            // The repository owns its handles; keep this physical connection for temporary tables.
            var handle = (java.sql.Connection) java.lang.reflect.Proxy.newProxyInstance(
                    java.sql.Connection.class.getClassLoader(), new Class<?>[]{java.sql.Connection.class},
                    (proxy, method, args) -> {
                        if (method.getName().equals("close")) return null;
                        try { return method.invoke(connection, args); }
                        catch (java.lang.reflect.InvocationTargetException failure) { throw failure.getCause(); }
                    });
            var repository = new MySqlTaskRepository(() -> handle);
            var task = repository.findByProjectId(11).get(0);
            assertEquals(raw, task.getTaskProgress());
            assertEquals(initial, task.getStatusName());
            task.next();
            assertEquals(advanced, task.getTaskProgress());
            assertEquals(result, task.getStatusName());
            assertEquals(raw, repository.findByProjectId(11).get(0).getTaskProgress());
            assertEquals(MutationResult.APPLIED, repository.updateProgress(11, "Task", task.getTaskProgress()));
            var reloaded = repository.findByProjectId(11).get(0);
            assertEquals(advanced, reloaded.getTaskProgress());
            assertEquals(result, reloaded.getStatusName());
        }
    }
}
