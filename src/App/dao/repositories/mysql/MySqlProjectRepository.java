package App.dao.repositories.mysql;

import App.dao.SingletonConnexionDB;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import App.dao.repositories.TaskRepository.NewTask;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Objects;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

public class MySqlProjectRepository implements ProjectRepository {
    private static final Logger LOGGER = Logger.getLogger(MySqlProjectRepository.class.getName());
    private static final String OVERVIEW_COLUMNS =
            "p.id, p.project_name, p.start_date, p.end_date, p.estimated_time";
    private static final String SUMMARY_COLUMNS = OVERVIEW_COLUMNS + ", p.client_id, c.name AS client_name";
    private static final String ASSIGNED_TO_EMPLOYEE =
            " WHERE EXISTS (SELECT 1 FROM project_task t WHERE t.id = p.id AND t.assigned = ?)";

    private final Supplier<Connection> connections;

    public MySqlProjectRepository() {
        this(SingletonConnexionDB.getInstance()::getConnection);
    }

    MySqlProjectRepository(Supplier<Connection> connections) {
        this.connections = Objects.requireNonNull(connections);
    }

    @Override
    public List<ProjectOverview> findActiveForAdmin() {
        return query("SELECT " + OVERVIEW_COLUMNS + " FROM project_info p WHERE p.end_date > NOW()",
                statement -> {}, this::readOverview);
    }

    @Override
    public List<ProjectOverview> findAssignedForEmployee(int employeeId) {
        return query("SELECT DISTINCT " + OVERVIEW_COLUMNS + " FROM project_info p" + ASSIGNED_TO_EMPLOYEE,
                statement -> statement.setInt(1, employeeId), this::readOverview);
    }

    @Override
    public List<ProjectSummary> findAllSummariesForAdmin() {
        return query("SELECT " + SUMMARY_COLUMNS + " FROM project_info p JOIN client c ON c.id = p.client_id",
                statement -> {}, this::readSummary);
    }

    @Override
    public List<ProjectSummary> findSummariesForEmployee(int employeeId) {
        return query("SELECT DISTINCT " + SUMMARY_COLUMNS + " FROM project_info p JOIN client c ON c.id = p.client_id"
                        + ASSIGNED_TO_EMPLOYEE, statement -> statement.setInt(1, employeeId), this::readSummary);
    }

    @Override
    public Optional<ProjectDates> findDatesById(int projectId) {
        String sql = "SELECT p.start_date, p.end_date FROM project_info p WHERE p.id = ? LIMIT 1";
        return query(sql, statement -> statement.setInt(1, projectId),
                row -> new ProjectDates(row.getObject("start_date", LocalDate.class),
                        row.getObject("end_date", LocalDate.class))).stream().findFirst();
    }

    @Override
    public int suggestNextId() {
        return query("SELECT COALESCE(MAX(p.id), 0) + 1 FROM project_info p",
                statement -> {}, row -> row.getInt(1)).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("Unable to determine the next project ID"));
    }

    @Override
    public void add(NewProject project) {
        validateNewProject(project);
        try (Connection connection = getConnection()) {
            insert(connection, project);
        } catch (SQLException e) {
            throw new IllegalStateException("Unable to create project", e);
        }
    }

    @Override
    public CreationResult addWithTasks(NewProject project, List<NewTask> tasks) {
        validateNewProject(project);
        if (tasks == null || tasks.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Tasks are required");
        }
        List<NewTask> batch = List.copyOf(tasks);
        for (NewTask task : batch) {
            MySqlTaskRepository.validateNewTask(task);
            if (task.projectId() != project.id()) {
                throw new IllegalArgumentException("Task belongs to a different project");
            }
        }
        boolean committed = false;
        try (Connection connection = getConnection()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            try {
                CreationResult result = insertBatch(connection, project, batch);
                if (result == CreationResult.CREATED) {
                    connection.commit();
                    committed = true;
                } else {
                    // A rejection may follow successful inserts: never commit a partial batch.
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
            if (committed) {
                LOGGER.log(Level.WARNING, "Project and tasks committed, but connection close failed", failure);
                return CreationResult.CREATED;
            }
            throw new IllegalStateException("Unable to create project with tasks", failure);
        }
    }

    private CreationResult insertBatch(Connection connection, NewProject project, List<NewTask> tasks)
            throws SQLException {
        // These checks reject existing identities; the schema has no uniqueness constraints.
        if (exists(connection, "project_info", project.id()) || exists(connection, "project_task", project.id())) {
            return CreationResult.PROJECT_ID_EXISTS;
        }
        if (!exists(connection, "client", project.clientId())) {
            return CreationResult.CLIENT_NOT_FOUND;
        }
        for (NewTask task : tasks) {
            if (!exists(connection, "employee", task.employeeId())) {
                return CreationResult.EMPLOYEE_NOT_FOUND;
            }
        }
        insert(connection, project);
        for (NewTask task : tasks) {
            if (MySqlTaskRepository.insert(connection, task) == TaskRepository.CreateResult.DUPLICATE_NAME) {
                return CreationResult.DUPLICATE_TASK_NAME;
            }
        }
        return CreationResult.CREATED;
    }

    private static boolean exists(Connection connection, String table, int id) throws SQLException {
        // Table names are fixed internal constants, never caller-supplied input.
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT id FROM " + table + " WHERE id = ? LIMIT 1 FOR UPDATE")) {
            statement.setInt(1, id);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next();
            }
        }
    }

    private static void validateNewProject(NewProject project) {
        if (project == null || project.id() <= 0 || project.name() == null || project.name().isBlank()
                || project.name().length() > 500 || project.startDate() == null || project.endDate() == null
                || project.endDate().isBefore(project.startDate()) || project.clientId() <= 0
                || project.estimatedDays() != ChronoUnit.DAYS.between(project.startDate(), project.endDate()) + 1) {
            throw new IllegalArgumentException("Invalid new project");
        }
    }

    private static void insert(Connection connection, NewProject project) throws SQLException {
        String sql = "INSERT INTO project_info (id, project_name, start_date, end_date, estimated_time, client_id)"
                + " VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, project.id());
            statement.setString(2, project.name());
            statement.setObject(3, project.startDate());
            statement.setObject(4, project.endDate());
            statement.setInt(5, project.estimatedDays());
            statement.setInt(6, project.clientId());
            if (statement.executeUpdate() != 1) {
                throw new SQLException("Expected one new project");
            }
        }
    }

    private ProjectOverview readOverview(ResultSet row) throws SQLException {
        return new ProjectOverview(row.getInt("id"), row.getString("project_name"),
                row.getObject("start_date", LocalDate.class), row.getObject("end_date", LocalDate.class),
                row.getInt("estimated_time"));
    }

    private ProjectSummary readSummary(ResultSet row) throws SQLException {
        return new ProjectSummary(readOverview(row), row.getInt("client_id"), row.getString("client_name"));
    }

    private <T> List<T> query(String sql, ParameterBinder binder, RowMapper<T> mapper) {
        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            binder.bind(statement);
            try (ResultSet rows = statement.executeQuery()) {
                List<T> results = new ArrayList<>();
                while (rows.next()) {
                    results.add(mapper.map(rows));
                }
                return results;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Unable to retrieve project data", e);
        }
    }

    private Connection getConnection() {
        Connection connection = connections.get();
        if (connection == null) {
            throw new IllegalStateException("Database connection unavailable");
        }
        return connection;
    }

    @FunctionalInterface
    private interface ParameterBinder {
        void bind(PreparedStatement statement) throws SQLException;
    }

    @FunctionalInterface
    private interface RowMapper<T> {
        T map(ResultSet row) throws SQLException;
    }
}
