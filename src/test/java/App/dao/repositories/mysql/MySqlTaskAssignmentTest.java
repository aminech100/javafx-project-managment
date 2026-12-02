package App.dao.repositories.mysql;

import App.dao.repositories.TaskRepository.AssignmentResult;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MySqlTaskAssignmentTest {
    @ParameterizedTest
    @EnumSource(AssignmentResult.class)
    void assignmentResultsUseOneTransactionAndOnlyAssignedWrites(AssignmentResult result) {
        var db = new JdbcFixture();
        switch (result) {
            case NOT_FOUND -> db.matches = List.of();
            case AMBIGUOUS -> db.matches = List.of(12, 13);
            case EMPLOYEE_NOT_FOUND -> db.employeeExists = false;
            case UNCHANGED -> db.assigned = 57;
            case ASSIGNED -> { }
        }
        assertEquals(result, db.repository().assignEmployee(11, "Shared", 57));
        boolean success = result == AssignmentResult.ASSIGNED || result == AssignmentResult.UNCHANGED;
        assertEquals(1, db.opens);
        assertEquals(1, db.closes);
        assertEquals(success ? 1 : 0, db.commits);
        assertEquals(success ? 0 : 1, db.rollbacks);
        assertEquals(result == AssignmentResult.ASSIGNED ? 1 : 0, db.updates);
        assertEquals(success ? 57 : 12, db.assigned);
        assertEquals(List.of("isolation", "autoCommit:false"), db.settings);
        assertEquals(result == AssignmentResult.NOT_FOUND || result == AssignmentResult.AMBIGUOUS
                ? List.of("task", "rollback", "close")
                : result == AssignmentResult.ASSIGNED
                ? List.of("task", "employee", "update", "commit", "close")
                : List.of("task", "employee", success ? "commit" : "rollback", "close"), db.events);
    }

    @Test
    void nonexistentEmployeeIsRejectedEvenWhenStoredIdAlreadyMatches() {
        var db = new JdbcFixture();
        db.assigned = 57;
        db.employeeExists = false;
        assertEquals(AssignmentResult.EMPLOYEE_NOT_FOUND, db.repository().assignEmployee(11, "Shared", 57));
        assertEquals(0, db.updates);
        assertEquals(1, db.rollbacks);
        assertEquals(0, db.commits);
    }

    @Test
    void invalidInputNeverObtainsConnection() {
        var db = new JdbcFixture();
        var repository = db.repository();
        for (int id : new int[]{0, -1}) {
            assertThrows(IllegalArgumentException.class, () -> repository.assignEmployee(id, "Shared", 57));
            assertThrows(IllegalArgumentException.class, () -> repository.assignEmployee(11, "Shared", id));
        }
        for (String name : Arrays.asList(null, "", " ", "x".repeat(501))) {
            assertThrows(IllegalArgumentException.class, () -> repository.assignEmployee(11, name, 57));
        }
        assertEquals(0, db.opens);
    }

    @Test
    void nameBoundaryIsAcceptedWithoutTrimming() {
        var db = new JdbcFixture();
        db.expectedName = " " + "x".repeat(499);
        assertEquals(AssignmentResult.ASSIGNED, db.repository().assignEmployee(11, db.expectedName, 57));
    }

    @ParameterizedTest
    @ValueSource(strings = {"task", "employee", "update", "commit", "runtime"})
    void transactionFailuresRollBackAndClose(String failure) {
        var db = new JdbcFixture();
        db.failure = failure;
        var error = assertThrows(IllegalStateException.class, () -> db.repository().assignEmployee(11, "Shared", 57));
        if (!failure.equals("runtime")) assertInstanceOf(SQLException.class, error.getCause());
        assertEquals(1, db.rollbacks);
        assertEquals(0, db.commits);
        assertEquals(1, db.closes);
        assertEquals(12, db.assigned);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 2})
    void unexpectedAffectedCountRollsBackTheUpdate(int count) {
        var db = new JdbcFixture();
        db.affectedRows = count;
        assertThrows(IllegalStateException.class, () -> db.repository().assignEmployee(11, "Shared", 57));
        assertEquals(1, db.updates);
        assertEquals(1, db.rollbacks);
        assertEquals(0, db.commits);
        assertEquals(12, db.assigned);
    }

    @Test
    void rollbackAndCloseFailuresAreSuppressedOnOriginalFailure() {
        var db = new JdbcFixture();
        db.failure = "update";
        db.failRollback = true;
        db.failClose = true;
        var error = assertThrows(IllegalStateException.class, () -> db.repository().assignEmployee(11, "Shared", 57));
        assertEquals("update failure", error.getCause().getMessage());
        assertEquals(List.of("rollback failure", "close failure"),
                Arrays.stream(error.getCause().getSuppressed()).map(Throwable::getMessage).toList());
        assertEquals(1, db.closes);
    }

    @ParameterizedTest
    @EnumSource(value = AssignmentResult.class, names = {"ASSIGNED", "UNCHANGED"})
    void successfulCommitRemainsSuccessfulWhenCloseFails(AssignmentResult result) {
        var db = new JdbcFixture();
        db.failClose = true;
        if (result == AssignmentResult.UNCHANGED) db.assigned = 57;
        assertEquals(result, db.repository().assignEmployee(11, "Shared", 57));
        assertEquals(1, db.commits);
        assertEquals(0, db.rollbacks);
        assertEquals(1, db.closes);
        assertEquals(57, db.assigned);
    }

    @Test
    void unavailableConnectionReportsFailure() {
        assertThrows(IllegalStateException.class,
                () -> new MySqlTaskRepository(() -> null).assignEmployee(11, "Shared", 57));
    }

    private static final class JdbcFixture {
        int opens, commits, rollbacks, closes, updates;
        int assigned = 12, affectedRows = 1;
        List<Integer> matches = List.of(12);
        boolean employeeExists = true, failRollback, failClose;
        String expectedName = "Shared", failure = "";
        final List<String> settings = new ArrayList<>();
        final List<String> events = new ArrayList<>();

        MySqlTaskRepository repository() { return new MySqlTaskRepository(this::open); }

        Connection open() {
            opens++;
            int previousAssignment = assigned;
            return proxy(Connection.class, (method, args) -> switch (method) {
                case "setTransactionIsolation" -> {
                    assertEquals(Connection.TRANSACTION_REPEATABLE_READ, args[0]);
                    settings.add("isolation"); yield null;
                }
                case "setAutoCommit" -> { settings.add("autoCommit:" + args[0]); yield null; }
                case "prepareStatement" -> statement((String) args[0]);
                case "commit" -> { events.add("commit"); fail("commit"); commits++; yield null; }
                case "rollback" -> {
                    events.add("rollback"); rollbacks++;
                    if (failRollback) throw new SQLException("rollback failure");
                    assigned = previousAssignment; yield null;
                }
                case "close" -> {
                    events.add("close"); closes++;
                    if (failClose) throw new SQLException("close failure");
                    yield null;
                }
                default -> throw new AssertionError("Unexpected connection call: " + method);
            });
        }

        PreparedStatement statement(String sql) {
            Map<Integer, Object> values = new HashMap<>();
            return proxy(PreparedStatement.class, (method, args) -> {
                if (method.startsWith("set")) { values.put((Integer) args[0], args[1]); return null; }
                if (method.equals("close")) return null;
                if (method.equals("executeQuery")) {
                    List<Integer> rows;
                    if (sql.equals("SELECT assigned FROM project_task WHERE id = ? AND task_name = ? LIMIT 2 FOR UPDATE")) {
                        assertEquals(Map.of(1, 11, 2, expectedName), values);
                        events.add("task"); fail("task");
                        rows = matches.size() == 1 ? List.of(assigned) : matches;
                    } else {
                        assertEquals("SELECT id FROM employee WHERE id = ? FOR UPDATE", sql);
                        assertEquals(Map.of(1, 57), values);
                        events.add("employee"); fail("employee");
                        rows = employeeExists ? List.of(57) : List.of();
                    }
                    int[] cursor = {-1};
                    return proxy(ResultSet.class, (call, ignored) -> switch (call) {
                        case "next" -> ++cursor[0] < rows.size();
                        case "getInt" -> rows.get(cursor[0]);
                        case "close" -> null;
                        default -> throw new AssertionError("Unexpected result call: " + call);
                    });
                }
                if (method.equals("executeUpdate")) {
                    assertEquals("UPDATE project_task SET assigned = ? WHERE id = ? AND task_name = ?", sql);
                    assertEquals(Map.of(1, 57, 2, 11, 3, expectedName), values);
                    events.add("update"); updates++; assigned = 57;
                    fail("update");
                    if (failure.equals("runtime")) throw new IllegalStateException("Runtime failure");
                    return affectedRows;
                }
                throw new AssertionError("Unexpected statement call: " + method);
            });
        }

        void fail(String step) throws SQLException {
            if (failure.equals(step)) throw new SQLException(step + " failure");
        }
    }

    @FunctionalInterface
    private interface Call { Object invoke(String method, Object[] args) throws Throwable; }

    private static <T> T proxy(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> call.invoke(method.getName(), args)));
    }
}
