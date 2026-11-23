package App.dao.repositories.mysql;

import App.dao.SingletonConnexionDB;
import App.dao.entities.Employee;
import App.dao.repositories.EmployeeRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class MySqlEmployeeRepository implements EmployeeRepository {
    @Override
    public List<Employee> findAll() {
        String sql = "SELECT id, name, department, designation, contact, email FROM employee";
        List<Employee> employees = new ArrayList<>();
        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            while (rows.next()) {
                employees.add(new Employee(
                        rows.getString("id"),
                        rows.getString("name"),
                        rows.getString("department"),
                        rows.getString("designation"),
                        rows.getString("contact"),
                        rows.getString("email")
                ));
            }
            return employees;
        } catch (SQLException e) {
            throw new IllegalStateException("Unable to retrieve employees", e);
        }
    }

    @Override
    public int suggestNextId() {
        String sql = "SELECT COALESCE(MAX(id), 0) + 1 FROM employee";
        try (Connection connection = getConnection();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            if (rows.next()) {
                return rows.getInt(1);
            }
            throw new IllegalStateException("Unable to determine the next employee ID");
        } catch (SQLException e) {
            throw new IllegalStateException("Unable to retrieve the next employee ID", e);
        }
    }

    @Override
    public void add(Employee employee, String gender, String username, String password) {
        try (Connection connection = getConnection()) {
            connection.setAutoCommit(false);
            try {
                int employeeId = insertEmployee(connection, employee, gender);
                insertCredentials(connection, employeeId, username, password);
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                try {
                    connection.rollback();
                } catch (SQLException rollbackFailure) {
                    e.addSuppressed(rollbackFailure);
                }
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Unable to create employee and login", e);
        }
    }

    private int insertEmployee(Connection connection, Employee employee, String gender) throws SQLException {
        String sql = "INSERT INTO employee(name, email, contact, department, designation, gender) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, employee.getEmpName());
            statement.setString(2, employee.getEmpEmail());
            statement.setString(3, employee.getEmpPhone());
            statement.setString(4, employee.getEmpDept());
            statement.setString(5, employee.getEmpDesignation());
            statement.setString(6, gender);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("Expected one new employee");
            }
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) {
                    throw new SQLException("Missing generated employee ID");
                }
                return keys.getInt(1);
            }
        }
    }

    private void insertCredentials(Connection connection, int employeeId, String username, String password)
            throws SQLException {
        String sql = "INSERT INTO employee_auth(id, username, password) VALUES (?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, employeeId);
            statement.setString(2, username);
            statement.setString(3, password);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("Expected one new employee login");
            }
        }
    }

    private Connection getConnection() {
        Connection connection = SingletonConnexionDB.getInstance().getConnection();
        if (connection == null) {
            throw new IllegalStateException("Database connection unavailable");
        }
        return connection;
    }
}
