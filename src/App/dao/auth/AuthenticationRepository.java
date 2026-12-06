package App.dao.auth;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.function.Supplier;

public class AuthenticationRepository {
    public enum Role { ADMIN_AUTH, EMPLOYEE_AUTH }

    private final Supplier<Connection> connections;

    public AuthenticationRepository(Supplier<Connection> connections) {
        this.connections = Objects.requireNonNull(connections);
    }

    public OptionalInt authenticate(Role role, String username, String password) throws SQLException {
        if (role == null || username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new IllegalArgumentException("A role, username and password are required");
        }
        String sql = switch (role) {
            case ADMIN_AUTH -> "SELECT id FROM ADMIN_AUTH WHERE username = ? AND password = ?";
            case EMPLOYEE_AUTH -> "SELECT id FROM EMPLOYEE_AUTH WHERE username = ? AND password = ?";
        };
        try (Connection connection = connections.get()) {
            if (connection == null) {
                throw new IllegalStateException("Database connection unavailable");
            }
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, username);
                statement.setString(2, password);
                try (ResultSet result = statement.executeQuery()) {
                    return result.next() ? OptionalInt.of(result.getInt("id")) : OptionalInt.empty();
                }
            }
        }
    }
}
