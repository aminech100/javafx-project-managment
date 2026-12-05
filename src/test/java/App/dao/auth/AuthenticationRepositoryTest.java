package App.dao.auth;

import App.dao.auth.AuthenticationRepository.Role;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.OptionalInt;
import java.util.function.Supplier;
import java.util.stream.Stream;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthenticationRepositoryTest {
    @Mock Supplier<Connection> connections;
    @Mock Connection connection;
    @Mock PreparedStatement statement;
    @Mock ResultSet rows;
    private AuthenticationRepository authentication;

    @BeforeEach
    void setUp() {
        authentication = new AuthenticationRepository(connections);
    }

    private void queryReturns(boolean found) throws SQLException {
        when(connections.get()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(rows);
        when(rows.next()).thenReturn(found);
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void authenticatesBothRolesAndClosesResourcesBeforeReturning(Role role) throws SQLException {
        queryReturns(true);
        when(rows.getInt("id")).thenReturn(42);
        assertEquals(OptionalInt.of(42), authentication.authenticate(role, "user", "test-only-password"));
        verify(connection).prepareStatement("SELECT id FROM " + role.name() + " WHERE username = ? AND password = ?");
        verify(statement).setString(1, "user");
        verify(statement).setString(2, "test-only-password");
        var order = inOrder(rows, statement, connection);
        order.verify(rows).close();
        order.verify(statement).close();
        order.verify(connection).close();
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void rejectedCredentialsReturnEmptyAndCloseResources(Role role) throws SQLException {
        queryReturns(false);
        assertTrue(authentication.authenticate(role, "user", "wrong-test-password").isEmpty());
        verify(rows, never()).getInt(anyString());
        verify(rows).close();
        verify(statement).close();
        verify(connection).close();
    }

    static Stream<Arguments> specialCredentials() {
        return Stream.of(
                Arguments.of(Role.ADMIN_AUTH, "' OR 1=1 --", "test-only-password"),
                Arguments.of(Role.EMPLOYEE_AUTH, "user", "' OR '1'='1"),
                Arguments.of(Role.ADMIN_AUTH, "O'Connor", " quote' and \"double\" "),
                Arguments.of(Role.EMPLOYEE_AUTH, " مستخدم ", " mot de passe "));
    }

    @ParameterizedTest
    @MethodSource("specialCredentials")
    void specialCharactersAreBoundUnchangedAsData(Role role, String user, String password) throws SQLException {
        queryReturns(false);
        assertTrue(authentication.authenticate(role, user, password).isEmpty());
        verify(connection).prepareStatement("SELECT id FROM " + role.name() + " WHERE username = ? AND password = ?");
        verify(statement).setString(1, user);
        verify(statement).setString(2, password);
        verify(statement).executeQuery();
    }

    static Stream<Arguments> invalidCredentials() {
        return Stream.of(Arguments.of(null, "user", "password"),
                Arguments.of(Role.ADMIN_AUTH, null, "password"),
                Arguments.of(Role.EMPLOYEE_AUTH, "", "password"),
                Arguments.of(Role.ADMIN_AUTH, "   ", "password"),
                Arguments.of(Role.EMPLOYEE_AUTH, "user", null),
                Arguments.of(Role.ADMIN_AUTH, "user", ""),
                Arguments.of(Role.EMPLOYEE_AUTH, "user", "   "));
    }

    @ParameterizedTest
    @MethodSource("invalidCredentials")
    void invalidInputNeverOpensConnection(Role role, String user, String password) {
        assertThrows(IllegalArgumentException.class, () -> authentication.authenticate(role, user, password));
        verifyNoInteractions(connections);
    }

    @Test
    void unavailableConnectionPropagatesWithoutSuccessfulAuthentication() {
        when(connections.get()).thenThrow(new IllegalStateException("Database connection unavailable"));
        assertThrows(IllegalStateException.class,
                () -> authentication.authenticate(Role.ADMIN_AUTH, "user", "password"));
    }

    @Test
    void nullConnectionIsRejectedExplicitly() {
        assertThrows(IllegalStateException.class,
                () -> authentication.authenticate(Role.EMPLOYEE_AUTH, "user", "password"));
    }

    @Test
    void preparationFailureClosesConnection() throws SQLException {
        when(connections.get()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenThrow(new SQLException("test preparation failure"));
        assertThrows(SQLException.class, () -> authentication.authenticate(Role.ADMIN_AUTH, "user", "password"));
        verify(connection).close();
    }

    @Test
    void bindingFailureClosesStatementAndConnection() throws SQLException {
        when(connections.get()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        doNothing().when(statement).setString(1, "user");
        doThrow(new SQLException("test binding failure")).when(statement).setString(2, "password");
        assertThrows(SQLException.class, () -> authentication.authenticate(Role.ADMIN_AUTH, "user", "password"));
        verify(statement, never()).executeQuery();
        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void executionFailureClosesStatementAndConnection() throws SQLException {
        when(connections.get()).thenReturn(connection);
        when(connection.prepareStatement(anyString())).thenReturn(statement);
        when(statement.executeQuery()).thenThrow(new SQLException("test execution failure"));
        assertThrows(SQLException.class, () -> authentication.authenticate(Role.EMPLOYEE_AUTH, "user", "password"));
        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void rowReadFailureClosesAllResources() throws SQLException {
        queryReturns(true);
        when(rows.getInt("id")).thenThrow(new SQLException("test read failure"));
        assertThrows(SQLException.class, () -> authentication.authenticate(Role.ADMIN_AUTH, "user", "password"));
        verify(rows).close();
        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void cleanupFailureDoesNotReturnSuccessfulAuthentication() throws SQLException {
        queryReturns(true);
        when(rows.getInt("id")).thenReturn(42);
        doThrow(new SQLException("test cleanup failure")).when(rows).close();
        assertThrows(SQLException.class, () -> authentication.authenticate(Role.EMPLOYEE_AUTH, "user", "password"));
        verify(statement).close();
        verify(connection).close();
    }
}
