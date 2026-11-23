package App.dao.repositories.mysql;

import App.dao.SingletonConnexionDB;
import App.dao.repositories.ProjectRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class MySqlProjectRepository implements ProjectRepository {
    private static final String OVERVIEW_COLUMNS =
            "p.id, p.project_name, p.start_date, p.end_date, p.estimated_time";
    private static final String SUMMARY_COLUMNS = OVERVIEW_COLUMNS + ", p.client_id, c.name AS client_name";
    private static final String ASSIGNED_TO_EMPLOYEE =
            " WHERE EXISTS (SELECT 1 FROM project_task t WHERE t.id = p.id AND t.assigned = ?)";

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
        String sql = "INSERT INTO project_info (id, project_name, start_date, end_date, estimated_time, client_id)"
                + " VALUES (?, ?, ?, ?, ?, ?)";
        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, project.id());
            statement.setString(2, project.name());
            statement.setObject(3, project.startDate());
            statement.setObject(4, project.endDate());
            statement.setInt(5, project.estimatedDays());
            statement.setInt(6, project.clientId());
            if (statement.executeUpdate() != 1) {
                throw new IllegalStateException("Expected one new project");
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Unable to create project", e);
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
        Connection connection = SingletonConnexionDB.getInstance().getConnection();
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
