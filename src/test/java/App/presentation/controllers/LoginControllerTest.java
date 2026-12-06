package App.presentation.controllers;

import App.IntroPageAdmin;
import App.IntroPageEmployee;
import App.dao.auth.AuthenticationRepository;
import App.dao.auth.AuthenticationRepository.Role;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.Pane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import java.io.IOException;
import java.sql.SQLException;
import java.util.OptionalInt;
import static App.presentation.controllers.JavaFxTestSupport.onJavaFxThread;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LoginControllerTest {
    @ParameterizedTest
    @CsvSource({"false,false", "true,true"})
    void missingOrConflictingRoleDoesNotAuthenticate(boolean admin, boolean employee) throws Exception {
        onJavaFxThread(() -> {
            AuthenticationRepository authentication = mock(AuthenticationRepository.class);
            try (var form = new LoginForm(authentication)) {
                form.controller.adminToggle.setSelected(admin);
                form.controller.employeeToggle.setSelected(employee);
                form.submit();
                assertEquals("Êtes-vous un responsable ou un employé?", form.message());
                verifyNoInteractions(authentication);
                assertSame(form.loginScene, form.stage.getScene());
            }
        });
    }

    @ParameterizedTest
    @CsvSource({"'',password", "'   ',password", "user,''", "user,'   '"})
    void missingCredentialsDoNotReachDatabase(String username, String password) throws Exception {
        onJavaFxThread(() -> {
            AuthenticationRepository authentication = mock(AuthenticationRepository.class);
            try (var form = new LoginForm(authentication)) {
                form.select(Role.ADMIN_AUTH);
                form.username().setText(username);
                form.password().setText(password);
                form.submit();
                assertEquals("Veuillez saisir votre nom d'utilisateur et votre mot de passe.", form.message());
                verifyNoInteractions(authentication);
                assertSame(form.loginScene, form.stage.getScene());
            }
        });
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void failedAuthenticationKeepsLoginScreenAndUsesSelectedRole(Role role) throws Exception {
        onJavaFxThread(() -> {
            AuthenticationRepository authentication = mock(AuthenticationRepository.class);
            when(authentication.authenticate(role, "user", "test-only-password")).thenReturn(OptionalInt.empty());
            try (var form = new LoginForm(authentication)) {
                form.select(role);
                // Programmatic selection can leave the legacy field unset or stale.
                form.controller.userRole = "UNTRUSTED_TABLE";
                form.submit();
                verify(authentication).authenticate(role, "user", "test-only-password");
                assertEquals(role.name(), form.controller.getUserRole());
                assertEquals("Nom d'utilisateur ou mot de passe incorrect ! Réessayez", form.message());
                assertSame(form.loginScene, form.stage.getScene());
            }
        });
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void databaseFailuresStayOnLoginScreenWithSafeMessage(boolean connectionFailure) throws Exception {
        onJavaFxThread(() -> {
            AuthenticationRepository authentication = mock(AuthenticationRepository.class);
            Exception error = connectionFailure
                    ? new IllegalStateException("jdbc:mysql://private-host/db?password=test-only-secret")
                    : new SQLException("test-only-secret and private SQL diagnostics");
            when(authentication.authenticate(Role.EMPLOYEE_AUTH, "user", "test-only-password")).thenThrow(error);
            try (var form = new LoginForm(authentication)) {
                form.select(Role.EMPLOYEE_AUTH);
                assertDoesNotThrow(form::submit);
                assertEquals("Connexion à la base de données impossible. Réessayez plus tard.", form.message());
                assertFalse(form.message().contains("test-only-secret"));
                assertSame(form.loginScene, form.stage.getScene());
            }
        });
    }

    @Test
    void specialCharactersReachAuthenticationUnchanged() throws Exception {
        onJavaFxThread(() -> {
            AuthenticationRepository authentication = mock(AuthenticationRepository.class);
            String user = "O'Connor' OR 1=1 --";
            String password = " test-only ' password ";
            when(authentication.authenticate(Role.ADMIN_AUTH, user, password)).thenReturn(OptionalInt.empty());
            try (var form = new LoginForm(authentication)) {
                form.select(Role.ADMIN_AUTH);
                form.username().setText(user);
                form.password().setText(password);
                form.submit();
                verify(authentication).authenticate(Role.ADMIN_AUTH, user, password);
            }
        });
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    void successfulLoginPreservesRoleIdAndDashboardNavigation(Role role) throws Exception {
        onJavaFxThread(() -> {
            AuthenticationRepository authentication = mock(AuthenticationRepository.class);
            when(authentication.authenticate(role, "user", "test-only-password")).thenReturn(OptionalInt.of(42));
            IntroPageAdmin admin = mock(IntroPageAdmin.class);
            IntroPageEmployee employee = mock(IntroPageEmployee.class);
            Parent dashboard = new Pane();
            try (var form = new LoginForm(authentication)) {
                form.select(role);
                form.controller.userRole = null;
                try (var loaders = mockConstruction(FXMLLoader.class, (loader, context) -> {
                    String view = role == Role.ADMIN_AUTH ? "intropageadmin.fxml" : "intropageemployee.fxml";
                    assertTrue(context.arguments().get(0).toString().endsWith(view));
                    when(loader.load()).thenReturn(dashboard);
                    when(loader.getController()).thenReturn(role == Role.ADMIN_AUTH ? admin : employee);
                })) {
                    form.submit();
                    assertEquals(1, loaders.constructed().size());
                    assertSame(dashboard, form.stage.getScene().getRoot());
                    assertTrue(form.stage.isShowing());
                    assertEquals("", form.message());
                    if (role == Role.ADMIN_AUTH) {
                        verify(admin).setAdminId(42);
                        verify(admin).setUserRole("ADMIN_AUTH");
                        verify(admin).getAdminName(42);
                        verifyNoInteractions(employee);
                    } else {
                        verify(employee).setEmployeeId(42);
                        verify(employee).setUserRole("EMPLOYEE_AUTH");
                        verify(employee).getEmployeeName(42);
                        verify(employee).getProjectTableData();
                        assertEquals(42, form.controller.getEmployeeId());
                        verifyNoInteractions(admin);
                    }
                }
            }
        });
    }

    @Test
    void dashboardLoadFailureKeepsOriginalSceneAndShowsSafeMessage() throws Exception {
        onJavaFxThread(() -> {
            AuthenticationRepository authentication = mock(AuthenticationRepository.class);
            when(authentication.authenticate(Role.ADMIN_AUTH, "user", "test-only-password"))
                    .thenReturn(OptionalInt.of(42));
            try (var form = new LoginForm(authentication)) {
                form.select(Role.ADMIN_AUTH);
                try (var loaders = mockConstruction(FXMLLoader.class, (loader, context) ->
                        when(loader.load()).thenThrow(new IOException("private file diagnostics")))) {
                    assertDoesNotThrow(form::submit);
                    assertEquals(1, loaders.constructed().size());
                    assertSame(form.loginScene, form.stage.getScene());
                    assertEquals("Impossible d'ouvrir votre espace. Réessayez plus tard.", form.message());
                }
            }
        });
    }

    @Test
    void fxmlRoleActionsRemainMutuallyExclusive() throws Exception {
        onJavaFxThread(() -> {
            try (var form = new LoginForm(mock(AuthenticationRepository.class))) {
                form.controller.adminToggle.fire();
                assertTrue(form.controller.adminToggle.isSelected());
                assertFalse(form.controller.employeeToggle.isSelected());
                assertEquals("ADMIN_AUTH", form.controller.getUserRole());
                form.controller.employeeToggle.fire();
                assertTrue(form.controller.employeeToggle.isSelected());
                assertFalse(form.controller.adminToggle.isSelected());
                assertEquals("EMPLOYEE_AUTH", form.controller.getUserRole());
            }
        });
    }

    private static final class LoginForm implements AutoCloseable {
        final LoginController controller;
        final FXMLLoader loader;
        final Stage stage = new Stage();
        final Scene loginScene;

        LoginForm(AuthenticationRepository authentication) throws IOException {
            controller = new LoginController(authentication);
            loader = new FXMLLoader(LoginControllerTest.class.getResource("../views/loginpage.fxml"));
            loader.setControllerFactory(type -> controller);
            loginScene = new Scene(loader.load());
            stage.setScene(loginScene);
            stage.show();
            username().setText("user");
            password().setText("test-only-password");
        }

        void select(Role role) {
            controller.adminToggle.setSelected(role == Role.ADMIN_AUTH);
            controller.employeeToggle.setSelected(role == Role.EMPLOYEE_AUTH);
        }

        TextField username() { return (TextField) loader.getNamespace().get("username"); }
        TextField password() { return (TextField) loader.getNamespace().get("password"); }
        void submit() { ((Button) loader.getNamespace().get("loginbutton")).fire(); }
        String message() { return ((Label) loader.getNamespace().get("isConnected")).getText(); }
        @Override public void close() { stage.close(); }
    }
}
