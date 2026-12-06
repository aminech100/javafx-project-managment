package App.dao.repositories.mysql;

import App.dao.repositories.TaskRepository.AssignmentResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Opt in with -Depmt.mysql.integration=true and optional EPMT_MYSQL_URL/USER/PASSWORD environment variables.
 * Uses only session-local temporary InnoDB tables on the repository's physical connection.
 * These cases verify scoped writes and rollback, not cross-session uniqueness or lock contention.
 */
class MySqlTaskAssignmentIntegrationTest {
    @Test
    void assignmentCommitsOnlySelectedProjectAndPreservesEveryOtherField() throws Exception {
        try (var fixture = new Fixture(false)) {
            var before = fixture.snapshot();
            // A different case still follows the database collation, rather than Java string equality.
            assertEquals(AssignmentResult.ASSIGNED, fixture.repository.assignEmployee(11, "shared", 57));
            assertEquals(1, fixture.opens);
            assertEquals(1, fixture.commits);
            assertEquals(0, fixture.rollbacks);
            assertEquals(1, fixture.updateStatements);
            fixture.connection.rollback(); // A completed commit must survive this additional rollback.
            fixture.assertOnlyTargetChanged(before);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"missing-name", "missing-project", "ambiguous", "employee", "missing-current-employee"})
    void rejectionsLeaveEveryRowUnchanged(String rejection) throws Exception {
        try (var fixture = new Fixture(false)) {
            switch (rejection) {
                case "ambiguous" -> fixture.sql("INSERT INTO project_task VALUES (11, 'SHARED', '1 Jours', '2026-12-01', '2026-12-01', '0%', '#ff0000', '', 12)");
                case "employee" -> fixture.sql("DELETE FROM employee WHERE id = 57");
                case "missing-current-employee" -> {
                    fixture.sql("UPDATE project_task SET assigned = 57 WHERE id = 11 AND task_name = 'Shared'");
                    fixture.sql("DELETE FROM employee WHERE id = 57");
                }
            }
            var before = fixture.snapshot();
            var expected = switch (rejection) {
                case "missing-name", "missing-project" -> AssignmentResult.NOT_FOUND;
                case "ambiguous" -> AssignmentResult.AMBIGUOUS;
                default -> AssignmentResult.EMPLOYEE_NOT_FOUND;
            };
            assertEquals(expected, fixture.repository.assignEmployee(rejection.equals("missing-project") ? 13 : 11,
                    rejection.equals("missing-name") ? "Missing" : "Shared", 57));
            assertEquals(before, fixture.snapshot());
            assertEquals(1, fixture.opens);
            assertEquals(0, fixture.commits);
            assertEquals(1, fixture.rollbacks);
            assertEquals(0, fixture.updateStatements);
        }
    }

    @Test
    void validSameEmployeeReturnsUnchangedWithoutUpdate() throws Exception {
        try (var fixture = new Fixture(false)) {
            var before = fixture.snapshot();
            assertEquals(AssignmentResult.UNCHANGED, fixture.repository.assignEmployee(11, "Shared", 12));
            assertEquals(before, fixture.snapshot());
            assertEquals(1, fixture.commits);
            assertEquals(0, fixture.rollbacks);
            assertEquals(0, fixture.updateStatements);
            assertEquals(1, fixture.opens);
        }
    }

    @Test
    void taskWithMissingOldEmployeeCanBeAssignedToValidEmployee() throws Exception {
        try (var fixture = new Fixture(false)) {
            fixture.sql("DELETE FROM employee WHERE id = 12");
            var before = fixture.snapshot();
            assertEquals(AssignmentResult.ASSIGNED, fixture.repository.assignEmployee(11, "Shared", 57));
            fixture.assertOnlyTargetChanged(before);
            assertEquals(1, fixture.commits);
            assertEquals(0, fixture.rollbacks);
        }
    }

    @Test
    void genuineSqlFailureRollsBackAndPreservesAllRows() throws Exception {
        try (var fixture = new Fixture(true)) {
            var before = fixture.snapshot();
            var error = assertThrows(IllegalStateException.class, () -> fixture.repository.assignEmployee(11, "Shared", 57));
            var sqlFailure = assertInstanceOf(SQLException.class, error.getCause());
            assertEquals("23000", sqlFailure.getSQLState());
            assertEquals(before, fixture.snapshot());
            assertEquals(1, fixture.opens);
            assertEquals(0, fixture.commits);
            assertEquals(1, fixture.rollbacks);
            assertEquals(1, fixture.updateStatements);
        }
    }

    private static final class Fixture implements AutoCloseable {
        final Connection connection;
        final MySqlTaskRepository repository;
        int opens, commits, rollbacks, updateStatements;

        Fixture(boolean forceSqlFailure) throws Exception {
            assumeTrue(Boolean.getBoolean("epmt.mysql.integration"), "Opt-in real MySQL test disabled");
            connection = DriverManager.getConnection(System.getenv().getOrDefault("EPMT_MYSQL_URL",
                            "jdbc:mysql://localhost:3306/epmtdb?connectTimeout=3000&socketTimeout=5000"),
                    System.getenv().getOrDefault("EPMT_MYSQL_USER", "root"),
                    System.getenv().getOrDefault("EPMT_MYSQL_PASSWORD", ""));
            try {
                // Complete all temporary-table DDL and seed data before the tested transaction.
                sql("CREATE TEMPORARY TABLE employee (id INT PRIMARY KEY) ENGINE=InnoDB");
                sql("""
                        CREATE TEMPORARY TABLE project_task (
                            id INT NOT NULL, task_name VARCHAR(500) NOT NULL, task_time VARCHAR(500) NOT NULL,
                            task_start_date DATE NOT NULL, task_end_date DATE NOT NULL,
                            progress VARCHAR(100) NOT NULL, color VARCHAR(100) NOT NULL,
                            dependency VARCHAR(100) NOT NULL, assigned INT NOT NULL
                        ) ENGINE=InnoDB DEFAULT CHARSET=utf8 COLLATE=utf8_general_ci
                        """);
                sql("INSERT INTO employee VALUES (12), (57)");
                sql("INSERT INTO project_task VALUES (11, 'Shared', '1 Jours', '2026-12-01', '2026-12-01', '30%', '#000000', '', 12)");
                sql("INSERT INTO project_task VALUES (12, 'Shared', '1 Jours', '2026-12-01', '2026-12-01', '60%', '#000000', '', 12)");
                sql("INSERT INTO project_task VALUES (11, 'Other', '1 Jours', '2026-12-01', '2026-12-01', '0%', '#ffffff', 'Shared', 12)");
                if (forceSqlFailure) {
                    sql("UPDATE project_task SET assigned = 57 WHERE id = 12");
                    // Test-only constraint: the new (color, assigned) pair conflicts with project 12.
                    sql("ALTER TABLE project_task ADD UNIQUE KEY test_assignment_failure (color, assigned)");
                }
                Connection handle = (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                        new Class<?>[]{Connection.class}, (proxy, method, args) -> {
                            if (method.getName().equals("close")) return null;
                            if (method.getName().equals("commit")) commits++;
                            if (method.getName().equals("rollback")) rollbacks++;
                            if (method.getName().equals("prepareStatement") && ((String) args[0]).startsWith("UPDATE project_task SET assigned")) {
                                updateStatements++;
                            }
                            try {
                                return method.invoke(connection, args);
                            } catch (InvocationTargetException failure) {
                                throw failure.getCause();
                            }
                        });
                repository = new MySqlTaskRepository(() -> { opens++; return handle; });
            } catch (Exception | Error failure) {
                try { connection.close(); } catch (SQLException closeFailure) { failure.addSuppressed(closeFailure); }
                throw failure;
            }
        }

        void sql(String sql) throws SQLException {
            try (var statement = connection.createStatement()) { statement.executeUpdate(sql); }
        }

        List<List<String>> snapshot() throws SQLException {
            List<List<String>> result = new ArrayList<>();
            try (var statement = connection.createStatement();
                 var rows = statement.executeQuery("SELECT id, task_name, task_time, task_start_date, task_end_date, progress, color, dependency, assigned FROM project_task ORDER BY id, task_name, assigned")) {
                while (rows.next()) {
                    List<String> row = new ArrayList<>();
                    for (int i = 1; i <= 9; i++) row.add(rows.getString(i));
                    result.add(row);
                }
            }
            return result;
        }

        void assertOnlyTargetChanged(List<List<String>> before) throws SQLException {
            List<List<String>> expected = new ArrayList<>();
            for (var row : before) {
                var copy = new ArrayList<>(row);
                if (copy.get(0).equals("11") && copy.get(1).equals("Shared")) copy.set(8, "57");
                expected.add(copy);
            }
            assertEquals(expected, snapshot());
        }

        @Override public void close() throws SQLException { connection.close(); }
    }
}
