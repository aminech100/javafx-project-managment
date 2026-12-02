package App.dao.repositories.mysql;

import App.dao.repositories.ProjectRepository.CreationResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;

import static App.dao.repositories.mysql.MySqlProjectCreationTest.PROJECT;
import static App.dao.repositories.mysql.MySqlProjectCreationTest.task;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Opt in with -Depmt.mysql.integration=true. Optional EPMT_MYSQL_URL/USER/PASSWORD environment variables.
 * All SQL uses session-local temporary tables; no permanent table is read or modified.
 * These tests prove atomicity, not concurrent identity uniqueness in the application schema.
 */
class MySqlProjectCreationIntegrationTest {
    @Test
    void successfulBatchReallyCommitsProjectAndEveryTask() throws Exception {
        try (var fixture = new Fixture(false)) {
            assertEquals(CreationResult.CREATED, fixture.repository.addWithTasks(PROJECT,
                    List.of(task(73, "First"), task(73, "Second"))));
            assertEquals(1, fixture.opens);
            assertEquals(1, fixture.commits);
            assertEquals(0, fixture.rollbacks);
            // An additional rollback must not erase the successfully committed rows.
            fixture.connection.rollback();
            fixture.assertRows(2, 3);
            try (var statement = fixture.connection.createStatement();
                 var rows = statement.executeQuery("SELECT task_name, task_time, progress, assigned FROM project_task WHERE id = 73 ORDER BY task_name")) {
                assertTrue(rows.next());
                assertEquals("First", rows.getString(1));
                assertEquals("1 Jours", rows.getString(2));
                assertEquals("0%", rows.getString(3));
                assertEquals(12, rows.getInt(4));
                assertTrue(rows.next());
                assertEquals("Second", rows.getString(1));
                assertFalse(rows.next());
            }
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"duplicate", "employee", "client", "project", "orphan"})
    void expectedRejectionReallyRollsBackAndPreservesUnrelatedRows(String rejection) throws Exception {
        try (var fixture = new Fixture(false)) {
            int projects = 1, tasks = 1;
            switch (rejection) {
                case "employee" -> fixture.sql("DELETE FROM employee WHERE id = 12");
                case "client" -> fixture.sql("DELETE FROM client WHERE id = 5");
                case "project" -> {
                    fixture.sql("INSERT INTO project_info VALUES (73, 'Existing', '2026-12-01', '2026-12-01', 1, 5)");
                    projects++;
                }
                case "orphan" -> {
                    fixture.sql("INSERT INTO project_task VALUES (73, 'Orphan', '1 Jours', '2026-12-01', '2026-12-01', '0%', '#ff0000', '', 12)");
                    tasks++;
                }
            }
            var expected = switch (rejection) {
                case "duplicate" -> CreationResult.DUPLICATE_TASK_NAME;
                case "employee" -> CreationResult.EMPLOYEE_NOT_FOUND;
                case "client" -> CreationResult.CLIENT_NOT_FOUND;
                default -> CreationResult.PROJECT_ID_EXISTS;
            };
            // The second name differs only in case; comparison is performed by MySQL's collation.
            assertEquals(expected, fixture.repository.addWithTasks(PROJECT,
                    List.of(task(73, "First"), task(73, "FIRST"))));
            assertEquals(1, fixture.opens);
            assertEquals(0, fixture.commits);
            assertEquals(1, fixture.rollbacks);
            fixture.assertRows(projects, tasks);
        }
    }

    @Test
    void realSqlFailureOnSecondTaskRollsBackProjectAndFirstTask() throws Exception {
        // A test-only unique color constraint forces a genuine SQL failure after the first task insert.
        try (var fixture = new Fixture(true)) {
            var failure = assertThrows(IllegalStateException.class, () -> fixture.repository.addWithTasks(PROJECT,
                    List.of(task(73, "First"), task(73, "Second"))));
            assertInstanceOf(SQLException.class, failure.getCause());
            assertEquals("23000", ((SQLException) failure.getCause()).getSQLState());
            assertEquals(1, fixture.opens);
            assertEquals(0, fixture.commits);
            assertEquals(1, fixture.rollbacks);
            fixture.assertRows(1, 1);
        }
    }

    private static final class Fixture implements AutoCloseable {
        final Connection connection;
        final MySqlProjectRepository repository;
        int opens, commits, rollbacks;

        Fixture(boolean forceSqlFailure) throws Exception {
            assumeTrue(Boolean.getBoolean("epmt.mysql.integration"), "Opt-in real MySQL test disabled");
            String url = System.getenv().getOrDefault("EPMT_MYSQL_URL",
                    "jdbc:mysql://localhost:3306/epmtdb?connectTimeout=3000&socketTimeout=5000");
            connection = DriverManager.getConnection(url,
                    System.getenv().getOrDefault("EPMT_MYSQL_USER", "root"),
                    System.getenv().getOrDefault("EPMT_MYSQL_PASSWORD", ""));
            try {
                // DDL and seed data run before the tested transaction. All four tables shadow permanent names.
                sql("CREATE TEMPORARY TABLE client (id INT PRIMARY KEY) ENGINE=InnoDB");
                sql("CREATE TEMPORARY TABLE employee (id INT PRIMARY KEY) ENGINE=InnoDB");
                sql("""
                        CREATE TEMPORARY TABLE project_info (
                            id INT NOT NULL, project_name VARCHAR(500) NOT NULL,
                            start_date DATE NOT NULL, end_date DATE NOT NULL,
                            estimated_time INT NOT NULL, client_id INT NOT NULL
                        ) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE=utf8_general_ci
                        """);
                sql("""
                        CREATE TEMPORARY TABLE project_task (
                            id INT NOT NULL, task_name VARCHAR(500) NOT NULL, task_time VARCHAR(500) NOT NULL,
                            task_start_date DATE NOT NULL, task_end_date DATE NOT NULL,
                            progress VARCHAR(100) NOT NULL, color VARCHAR(100) NOT NULL,
                            dependency VARCHAR(100) NOT NULL, assigned INT NOT NULL
                        ) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE=utf8_general_ci
                        """);
                if (forceSqlFailure) sql("ALTER TABLE project_task ADD UNIQUE KEY test_color_failure (color)");
                sql("INSERT INTO client VALUES (5)");
                sql("INSERT INTO employee VALUES (12)");
                sql("INSERT INTO project_info VALUES (999, 'Unrelated', '2026-12-01', '2026-12-01', 1, 5)");
                sql("INSERT INTO project_task VALUES (999, 'Unrelated', '1 Jours', '2026-12-01', '2026-12-01', '0%', '#ffffff', '', 12)");
                Connection handle = (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                        new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                            if (method.getName().equals("close")) return null;
                            if (method.getName().equals("commit")) commits++;
                            if (method.getName().equals("rollback")) rollbacks++;
                            try {
                                return method.invoke(connection, args);
                            } catch (InvocationTargetException failure) {
                                throw failure.getCause();
                            }
                        });
                repository = new MySqlProjectRepository(() -> { opens++; return handle; });
            } catch (Exception | Error failure) {
                try { connection.close(); } catch (SQLException closeFailure) { failure.addSuppressed(closeFailure); }
                throw failure;
            }
        }

        void sql(String sql) throws SQLException {
            try (var statement = connection.createStatement()) { statement.executeUpdate(sql); }
        }

        void assertRows(int projects, int tasks) throws SQLException {
            assertEquals(projects, count("project_info", ""));
            assertEquals(tasks, count("project_task", ""));
            assertEquals(1, count("project_info", " WHERE id = 999 AND project_name = 'Unrelated'"));
            assertEquals(1, count("project_task", " WHERE id = 999 AND task_name = 'Unrelated'"));
        }

        int count(String table, String where) throws SQLException {
            try (var statement = connection.createStatement();
                 var rows = statement.executeQuery("SELECT COUNT(*) FROM " + table + where)) {
                assertTrue(rows.next());
                return rows.getInt(1);
            }
        }

        @Override public void close() throws SQLException { connection.close(); }
    }
}
