package App.dao.repositories.mysql;

import App.dao.SingletonConnexionDB;
import App.dao.entities.Task;
import App.dao.repositories.TaskRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public class MySqlTaskRepository implements TaskRepository {
    private static final Logger LOGGER = Logger.getLogger(MySqlTaskRepository.class.getName());
    private static final String TASK_KEY = " WHERE id = ? AND task_name = ?";
    private final Supplier<Connection> connections;

    public MySqlTaskRepository() {
        this(SingletonConnexionDB.getInstance()::getConnection);
    }

    MySqlTaskRepository(Supplier<Connection> connections) {
        this.connections = Objects.requireNonNull(connections);
    }

    @Override
    public List<Task> findByProjectId(int projectId) {
        return read(projectId, """
                SELECT t.task_name, t.task_time, t.task_start_date, t.task_end_date, t.progress,
                       t.color, t.dependency, e.name AS assigned_name
                FROM project_task t JOIN employee e ON t.assigned = e.id
                WHERE t.id = ?
                """, row -> new Task.Builder(row.getString("task_name"))
                .taskTime(row.getString("task_time"))
                .taskStartDate(row.getString("task_start_date"))
                .taskEndDate(row.getString("task_end_date"))
                .taskProgress(row.getString("progress"))
                .taskColor(row.getString("color"))
                .taskDependency(row.getString("dependency"))
                .taskAssigned(row.getString("assigned_name"))
                .build());
    }

    @Override
    public List<String> findDependencyNamesByProjectId(int projectId) {
        return read(projectId, "SELECT t.task_name FROM project_task t WHERE t.id = ?",
                row -> row.getString("task_name"));
    }

    @Override
    public List<GanttTask> findGanttTasksByProjectId(int projectId) {
        return read(projectId, """
                SELECT t.task_name, t.task_start_date, t.task_end_date, t.color
                FROM project_task t WHERE t.id = ?
                """, row -> new GanttTask(row.getString("task_name"),
                row.getObject("task_start_date", LocalDate.class),
                row.getObject("task_end_date", LocalDate.class), row.getString("color")));
    }

    @Override
    public CreateResult add(NewTask task) {
        validateNewTask(task);
        return inTransaction(connection -> insert(connection, task));
    }

    static void validateNewTask(NewTask task) {
        if (task == null) {
            throw new IllegalArgumentException("Invalid new task");
        }
        validateKey(task.projectId(), task.name());
        if (task.name().isBlank() || task.name().length() > 500
                || task.startDate() == null || task.endDate() == null || task.endDate().isBefore(task.startDate())
                || task.durationDays() != ChronoUnit.DAYS.between(task.startDate(), task.endDate()) + 1
                || task.employeeId() <= 0 || task.color() == null || task.color().isBlank()
                || task.color().length() > 100 || task.dependencyName() == null || task.dependencyName().length() > 100) {
            throw new IllegalArgumentException("Invalid new task");
        }
    }

    // Caller validates the request and owns the connection/transaction.
    static CreateResult insert(Connection connection, NewTask task) throws SQLException {
        if (!lockMatches(connection, task.projectId(), task.name()).isEmpty()) {
            return CreateResult.DUPLICATE_NAME;
        }
        String sql = """
                INSERT INTO project_task
                    (id, task_name, task_time, task_start_date, task_end_date, progress, color, dependency, assigned)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, task.projectId());
            statement.setString(2, task.name());
            statement.setString(3, task.durationDays() + " Jours");
            statement.setObject(4, task.startDate());
            statement.setObject(5, task.endDate());
            statement.setString(6, "0%");
            statement.setString(7, task.color());
            statement.setString(8, task.dependencyName());
            statement.setInt(9, task.employeeId());
            requireOne(statement.executeUpdate());
        }
        return CreateResult.CREATED;
    }

    @Override
    public MutationResult updateProgress(int projectId, String taskName, String progress) {
        if (progress == null || progress.length() > 100) {
            throw new IllegalArgumentException("Invalid task progress");
        }
        return mutate(projectId, taskName, (connection, storedProgress) -> {
            if (progress.equals(storedProgress)) {
                return;
            }
            try (PreparedStatement statement = connection.prepareStatement("UPDATE project_task SET progress = ?" + TASK_KEY)) {
                statement.setString(1, progress);
                statement.setInt(2, projectId);
                statement.setString(3, taskName);
                requireOne(statement.executeUpdate());
            }
        });
    }

    @Override
    public MutationResult delete(int projectId, String taskName) {
        return mutate(projectId, taskName, (connection, storedProgress) -> {
            try (PreparedStatement statement = connection.prepareStatement("DELETE FROM project_task" + TASK_KEY)) {
                statement.setInt(1, projectId);
                statement.setString(2, taskName);
                requireOne(statement.executeUpdate());
            }
        });
    }

    @Override
    public AssignmentResult assignEmployee(int projectId, String taskName, int employeeId) {
        var assignment = new TaskAssignment(projectId, taskName, employeeId);
        AssignmentResult committedResult = null;
        try (Connection connection = getConnection()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            try {
                AssignmentResult result = assignEmployee(connection, assignment);
                if (result == AssignmentResult.ASSIGNED || result == AssignmentResult.UNCHANGED) {
                    connection.commit();
                    committedResult = result;
                } else {
                    connection.rollback();
                }
                return result;
            } catch (SQLException | RuntimeException failure) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
                throw failure;
            }
        } catch (SQLException failure) {
            if (committedResult != null) {
                LOGGER.log(Level.WARNING, "Task assignment transaction committed, but connection close failed", failure);
                return committedResult;
            }
            throw new IllegalStateException("Unable to assign task employee", failure);
        }
    }

    private AssignmentResult assignEmployee(Connection connection, TaskAssignment assignment) throws SQLException {
        List<Integer> matches = new ArrayList<>(2);
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT assigned FROM project_task" + TASK_KEY + " LIMIT 2 FOR UPDATE")) {
            statement.setInt(1, assignment.projectId());
            statement.setString(2, assignment.taskName());
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) {
                    matches.add(rows.getInt(1));
                }
            }
        }
        if (matches.isEmpty()) {
            return AssignmentResult.NOT_FOUND;
        }
        if (matches.size() > 1) {
            return AssignmentResult.AMBIGUOUS;
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM employee WHERE id = ? FOR UPDATE")) {
            statement.setInt(1, assignment.employeeId());
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    return AssignmentResult.EMPLOYEE_NOT_FOUND;
                }
            }
        }
        if (matches.get(0) == assignment.employeeId()) {
            return AssignmentResult.UNCHANGED;
        }
        try (PreparedStatement statement = connection.prepareStatement("UPDATE project_task SET assigned = ?" + TASK_KEY)) {
            statement.setInt(1, assignment.employeeId());
            statement.setInt(2, assignment.projectId());
            statement.setString(3, assignment.taskName());
            requireOne(statement.executeUpdate());
        }
        return AssignmentResult.ASSIGNED;
    }

    private MutationResult mutate(int projectId, String taskName, TaskMutation mutation) {
        validateKey(projectId, taskName);
        return inTransaction(connection -> {
            List<String> matches = lockMatches(connection, projectId, taskName);
            if (matches.isEmpty()) {
                return MutationResult.NOT_FOUND;
            }
            if (matches.size() > 1) {
                return MutationResult.AMBIGUOUS;
            }
            mutation.apply(connection, matches.get(0));
            return MutationResult.APPLIED;
        });
    }

    private static List<String> lockMatches(Connection connection, int projectId, String taskName) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT progress FROM project_task" + TASK_KEY + " LIMIT 2 FOR UPDATE")) {
            statement.setInt(1, projectId);
            statement.setString(2, taskName);
            try (ResultSet rows = statement.executeQuery()) {
                List<String> matches = new ArrayList<>(2);
                while (rows.next()) {
                    matches.add(rows.getString(1));
                }
                return matches;
            }
        }
    }

    private <T> T inTransaction(Transaction<T> transaction) {
        try (Connection connection = getConnection()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            try {
                T result = transaction.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    e.addSuppressed(rollbackFailure);
                }
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Unable to complete task transaction", e);
        }
    }

    private <T> List<T> read(int projectId, String sql, RowMapper<T> mapper) {
        if (projectId <= 0) {
            throw new IllegalArgumentException("Invalid project ID");
        }
        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, projectId);
            try (ResultSet rows = statement.executeQuery()) {
                List<T> results = new ArrayList<>();
                while (rows.next()) {
                    results.add(mapper.map(rows));
                }
                return results;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Unable to retrieve project tasks", e);
        }
    }

    private Connection getConnection() {
        Connection connection = connections.get();
        if (connection == null) {
            throw new IllegalStateException("Database connection unavailable");
        }
        return connection;
    }

    private static void validateKey(int projectId, String taskName) {
        if (projectId <= 0 || taskName == null) {
            throw new IllegalArgumentException("Invalid project or task name");
        }
    }

    private static void requireOne(int updated) throws SQLException {
        if (updated != 1) {
            throw new SQLException("Expected exactly one affected task row");
        }
    }

    @FunctionalInterface
    private interface RowMapper<T> {
        T map(ResultSet row) throws SQLException;
    }

    @FunctionalInterface
    private interface Transaction<T> {
        T run(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    private interface TaskMutation {
        void apply(Connection connection, String storedProgress) throws SQLException;
    }
}
