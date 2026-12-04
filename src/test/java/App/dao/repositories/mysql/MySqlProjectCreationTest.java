package App.dao.repositories.mysql;

import App.dao.repositories.ProjectRepository;
import App.dao.repositories.ProjectRepository.NewProject;
import App.dao.repositories.TaskRepository;
import App.dao.repositories.TaskRepository.NewTask;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static App.dao.repositories.ProjectRepository.CreationResult.*;
import static org.junit.jupiter.api.Assertions.*;

class MySqlProjectCreationTest {
    static final LocalDate DATE = LocalDate.of(2026, 12, 1);
    static final NewProject PROJECT = new NewProject(73, "Project", DATE, DATE, 1, 5);

    static NewTask task(int id, String name) {
        return new NewTask(id, name, DATE, DATE, 1, "#000000", "", 12);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 3})
    void completeBatchCommitsOnceOnOneConnection(int count) {
        var db = new JdbcFixture();
        List<NewTask> tasks = new ArrayList<>();
        for (int i = 0; i < count; i++) tasks.add(task(73, "Task " + i));
        assertEquals(CREATED, db.repository().addWithTasks(PROJECT, tasks));
        assertEquals(1, db.opens);
        assertEquals(1, db.commits);
        assertEquals(0, db.rollbacks);
        assertEquals(1, db.closes);
        assertEquals(1, db.projects);
        assertEquals(count, db.names.size());
        assertEquals(List.of("isolation", "autoCommit:false"), db.settings);
        assertEquals("commit", db.events.get(db.events.size() - 2));
        assertEquals("close", db.events.get(db.events.size() - 1));
    }

    @Test
    void committedBatchRemainsCreatedWhenConnectionCloseFails() {
        var db = new JdbcFixture();
        db.failClose = true;
        assertEquals(CREATED, db.repository().addWithTasks(PROJECT,
                List.of(task(73, "First"), task(73, "Second"))));
        assertEquals(1, db.opens);
        assertEquals(1, db.commits);
        assertEquals(0, db.rollbacks);
        assertEquals(1, db.closes);
        assertEquals(1, db.projects);
        assertEquals(List.of("First", "Second"), db.names);
        assertEquals(List.of("commit", "close"), db.events.subList(db.events.size() - 2, db.events.size()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"project_info", "project_task", "client", "employee", "duplicate"})
    void expectedRejectionsRollBackAndNeverCommit(String rejection) {
        var db = new JdbcFixture();
        db.rejection = rejection;
        var expected = switch (rejection) {
            case "project_info", "project_task" -> PROJECT_ID_EXISTS;
            case "client" -> CLIENT_NOT_FOUND;
            case "employee" -> EMPLOYEE_NOT_FOUND;
            default -> DUPLICATE_TASK_NAME;
        };
        var tasks = List.of(task(73, "First"), task(73, "Second"));
        assertEquals(expected, db.repository().addWithTasks(PROJECT, tasks));
        assertEquals(0, db.commits);
        assertEquals(1, db.rollbacks);
        assertEquals(0, db.projects);
        assertTrue(db.names.isEmpty());
        if (rejection.equals("duplicate")) {
            assertTrue(db.events.contains("insert:First"));
            assertTrue(db.events.contains("insert:project"));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"project-sql", "task-sql", "project-count", "task-count", "commit"})
    void sqlAndAffectedRowFailuresRollBack(String failure) {
        var db = new JdbcFixture();
        db.failure = failure;
        var error = assertThrows(IllegalStateException.class,
                () -> db.repository().addWithTasks(PROJECT, List.of(task(73, "First"), task(73, "Second"))));
        assertInstanceOf(SQLException.class, error.getCause());
        assertEquals(1, db.rollbacks);
        assertEquals(0, db.projects);
        assertTrue(db.names.isEmpty());
        assertEquals(1, db.closes);
    }

    @Test
    void rollbackFailureIsSuppressedOnOriginalSqlFailure() {
        var db = new JdbcFixture();
        db.failure = "task-sql";
        db.failRollback = true;
        var error = assertThrows(IllegalStateException.class,
                () -> db.repository().addWithTasks(PROJECT, List.of(task(73, "First"), task(73, "Second"))));
        assertEquals("Task SQL failure", error.getCause().getMessage());
        assertEquals("Rollback failure", error.getCause().getSuppressed()[0].getMessage());
        assertEquals(1, db.closes);
    }

    @ParameterizedTest
    @ValueSource(strings = {"null-project", "id", "name", "long-name", "dates", "duration", "client",
            "null-list", "null-task", "task-project", "task-name", "task-dates", "task-duration", "task-employee",
            "task-color", "task-dependency"})
    void invalidRequestsNeverAcquireConnection(String invalid) {
        var db = new JdbcFixture();
        NewProject project = switch (invalid) {
            case "null-project" -> null;
            case "id" -> new NewProject(0, "P", DATE, DATE, 1, 5);
            case "name" -> new NewProject(73, " ", DATE, DATE, 1, 5);
            case "long-name" -> new NewProject(73, "x".repeat(501), DATE, DATE, 1, 5);
            case "dates" -> new NewProject(73, "P", DATE, DATE.minusDays(1), 1, 5);
            case "duration" -> new NewProject(73, "P", DATE, DATE, 2, 5);
            case "client" -> new NewProject(73, "P", DATE, DATE, 1, 0);
            default -> PROJECT;
        };
        List<NewTask> tasks = switch (invalid) {
            case "null-list" -> null;
            case "null-task" -> Arrays.asList(task(73, "First"), null);
            case "task-project" -> List.of(task(74, "Second"));
            case "task-name" -> List.of(task(73, " "));
            case "task-dates" -> List.of(new NewTask(73, "T", null, DATE, 1, "#000000", "", 12));
            case "task-duration" -> List.of(new NewTask(73, "T", DATE, DATE, 2, "#000000", "", 12));
            case "task-employee" -> List.of(new NewTask(73, "T", DATE, DATE, 1, "#000000", "", 0));
            case "task-color" -> List.of(new NewTask(73, "T", DATE, DATE, 1, null, "", 12));
            case "task-dependency" -> List.of(new NewTask(73, "T", DATE, DATE, 1, "#000000", null, 12));
            default -> List.of(task(73, "First"));
        };
        assertThrows(IllegalArgumentException.class, () -> db.repository().addWithTasks(project, tasks));
        assertEquals(0, db.opens);
    }

    @Test
    void unavailableConnectionReportsFailure() {
        var repository = new MySqlProjectRepository(() -> null);
        assertThrows(IllegalStateException.class, () -> repository.addWithTasks(PROJECT, List.of()));
    }

    @Test
    void standaloneTaskCreationKeepsValidationAndSqlBindings() {
        var db = new JdbcFixture();
        var repository = new MySqlTaskRepository(db::open);
        assertThrows(IllegalArgumentException.class, () -> repository.add(task(73, " ")));
        assertEquals(0, db.opens);
        assertEquals(TaskRepository.CreateResult.CREATED, repository.add(task(73, "First")));
        assertEquals(List.of("First"), db.names);
        assertEquals(1, db.commits);
        assertEquals(List.of(73, "First", "1 Jours", DATE, DATE, "0%", "#000000", "", 12), db.lastTaskValues);
    }

    private static final class JdbcFixture {
        int opens, commits, rollbacks, closes, projects;
        String rejection = "", failure = "";
        boolean failRollback;
        boolean failClose;
        final List<String> names = new ArrayList<>();
        final List<String> settings = new ArrayList<>();
        final List<String> events = new ArrayList<>();
        List<Object> lastTaskValues;

        MySqlProjectRepository repository() { return new MySqlProjectRepository(this::open); }

        Connection open() {
            opens++;
            return proxy(Connection.class, (method, args) -> switch (method) {
                case "setTransactionIsolation" -> {
                    assertEquals(Connection.TRANSACTION_REPEATABLE_READ, args[0]);
                    settings.add("isolation"); yield null;
                }
                case "setAutoCommit" -> { settings.add("autoCommit:" + args[0]); yield null; }
                case "prepareStatement" -> statement((String) args[0]);
                case "commit" -> {
                    events.add("commit");
                    if (failure.equals("commit")) throw new SQLException("Commit failure");
                    commits++; yield null;
                }
                case "rollback" -> {
                    rollbacks++; events.add("rollback");
                    if (failRollback) throw new SQLException("Rollback failure");
                    projects = 0; names.clear(); yield null;
                }
                case "close" -> {
                    closes++; events.add("close");
                    if (failClose) throw new SQLException("Close failure");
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
                    boolean match;
                    if (sql.startsWith("SELECT progress")) {
                        String name = (String) values.get(2);
                        match = names.stream().anyMatch(n -> n.toLowerCase(Locale.ROOT).equals(name.toLowerCase(Locale.ROOT)))
                                || rejection.equals("duplicate") && !names.isEmpty();
                    } else {
                        String table = sql.split(" FROM ")[1].split(" ")[0];
                        match = table.equals("client") || table.equals("employee");
                        if (table.equals(rejection)) match = !match;
                    }
                    boolean result = match;
                    int[] cursor = {0};
                    return proxy(ResultSet.class, (call, ignored) -> switch (call) {
                        case "next" -> result && cursor[0]++ == 0;
                        case "getString" -> "0%";
                        case "close" -> null;
                        default -> throw new AssertionError("Unexpected result call: " + call);
                    });
                }
                if (method.equals("executeUpdate")) {
                    if (sql.startsWith("INSERT INTO project_info")) {
                        if (failure.equals("project-sql")) throw new SQLException("Project SQL failure");
                        projects++; events.add("insert:project");
                        return failure.equals("project-count") ? 0 : 1;
                    }
                    if (failure.equals("task-sql") && !names.isEmpty()) throw new SQLException("Task SQL failure");
                    names.add((String) values.get(2)); events.add("insert:" + values.get(2));
                    lastTaskValues = new ArrayList<>();
                    for (int i = 1; i <= 9; i++) lastTaskValues.add(values.get(i));
                    return failure.equals("task-count") ? 0 : 1;
                }
                throw new AssertionError("Unexpected statement call: " + method);
            });
        }
    }

    @FunctionalInterface
    private interface Call { Object invoke(String method, Object[] args) throws Throwable; }

    private static <T> T proxy(Class<T> type, Call call) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> call.invoke(method.getName(), args)));
    }
}
