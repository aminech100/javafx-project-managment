package App.dao;

import org.junit.jupiter.api.Test;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class SingletonConnexionDBTest {
    private static final String DEFAULT_URL =
            "jdbc:mysql://localhost:3306/epmtdb?connectTimeout=3000&socketTimeout=5000";

    @Test
    void singletonManagerIsPreserved() {
        assertSame(SingletonConnexionDB.getInstance(), SingletonConnexionDB.getInstance());
    }

    @Test
    void missingEnvironmentUsesLocalDefaults() throws SQLException {
        Connection connection = mock(Connection.class);
        try (var driver = mockStatic(DriverManager.class)) {
            driver.when(() -> DriverManager.getConnection(DEFAULT_URL, "root", "")).thenReturn(connection);
            assertSame(connection, SingletonConnexionDB.openConnection(Map.of()));
            driver.verify(() -> DriverManager.getConnection(DEFAULT_URL, "root", ""));
        }
    }

    @Test
    void environmentOverridesAllConnectionSettingsWithoutTrimmingPassword() throws SQLException {
        String url = "jdbc:mysql://db.example.test:3306/testdb";
        Connection connection = mock(Connection.class);
        try (var driver = mockStatic(DriverManager.class)) {
            driver.when(() -> DriverManager.getConnection(url, "test-user", " test-only password "))
                    .thenReturn(connection);
            assertSame(connection, SingletonConnexionDB.openConnection(Map.of(
                    "EPMT_MYSQL_URL", url, "EPMT_MYSQL_USER", "test-user",
                    "EPMT_MYSQL_PASSWORD", " test-only password ")));
            driver.verify(() -> DriverManager.getConnection(url, "test-user", " test-only password "));
        }
    }

    @Test
    void partialConfigurationRetainsDefaultsAndAllowsEmptyPassword() throws SQLException {
        Connection connection = mock(Connection.class);
        try (var driver = mockStatic(DriverManager.class)) {
            driver.when(() -> DriverManager.getConnection(DEFAULT_URL, "test-user", "")).thenReturn(connection);
            assertSame(connection, SingletonConnexionDB.openConnection(Map.of(
                    "EPMT_MYSQL_USER", "test-user", "EPMT_MYSQL_PASSWORD", "")));
        }
    }

    @Test
    void singletonRequestsFreshConnectionsUsingActualEnvironment() throws SQLException {
        String url = System.getenv().getOrDefault("EPMT_MYSQL_URL", DEFAULT_URL);
        String user = System.getenv().getOrDefault("EPMT_MYSQL_USER", "root");
        String password = System.getenv().getOrDefault("EPMT_MYSQL_PASSWORD", "");
        Connection first = mock(Connection.class);
        Connection second = mock(Connection.class);
        try (var driver = mockStatic(DriverManager.class)) {
            driver.when(() -> DriverManager.getConnection(url, user, password)).thenReturn(first, second);
            assertSame(first, SingletonConnexionDB.getInstance().getConnection());
            assertSame(second, SingletonConnexionDB.getInstance().getConnection());
            driver.verify(() -> DriverManager.getConnection(url, user, password), times(2));
            verify(first, never()).close();
            verify(second, never()).close();
        }
    }

    @Test
    void driverFailureBecomesSafeExplicitFailure() {
        SQLException failure = new SQLException("jdbc:mysql://private-host/db?password=test-only-secret");
        try (var driver = mockStatic(DriverManager.class)) {
            driver.when(() -> DriverManager.getConnection(anyString(), anyString(), anyString()))
                    .thenThrow(failure);
            IllegalStateException error = assertThrows(IllegalStateException.class,
                    () -> SingletonConnexionDB.getInstance().getConnection());
            assertEquals("Database connection unavailable. Check EPMT_MYSQL_* configuration.", error.getMessage());
            assertNull(error.getCause());
        }
    }

    @Test
    void explicitlyEmptyUrlFailsInsteadOfSilentlyUsingLocalDatabase() {
        assertThrows(IllegalStateException.class,
                () -> SingletonConnexionDB.openConnection(Map.of("EPMT_MYSQL_URL", "")));
    }
}
