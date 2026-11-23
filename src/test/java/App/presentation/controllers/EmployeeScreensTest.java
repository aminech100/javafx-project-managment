package App.presentation.controllers;

import App.dao.entities.Employee;
import App.dao.repositories.EmployeeRepository;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static App.presentation.controllers.JavaFxTestSupport.onJavaFxThread;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EmployeeScreensTest {
    @Test
    void listsEmployeesAndUsesSameRepositoryWhenOpeningAddWindow() throws Exception {
        onJavaFxThread(() -> {
            FakeEmployeeRepository repository = new FakeEmployeeRepository();
            repository.employees.add(new Employee("7", "Existing employee", "Support", "Lead", "123", "a@example.test"));
            FXMLLoader loader = loadScreen("allemployee");
            AllEmployeeController list = loader.getController();
            list.setEmployeeRepository(repository);
            assertTrue(list.employeeTableView.getItems().isEmpty());
            list.refreshEmployees();
            assertEquals("Existing employee", list.employeeTableView.getItems().get(0).getEmpName());
            assertEquals("Total des employés : 1", list.employeeCountLabel.getText());

            Stage stage = new Stage();
            stage.setScene(new Scene(loader.getRoot()));
            List<Window> windowsBefore = List.copyOf(Window.getWindows());
            try {
                list.AddEmployeeBtn.fire();
                List<Window> newWindows = Window.getWindows().stream()
                        .filter(window -> !windowsBefore.contains(window))
                        .toList();
                assertEquals(1, newWindows.size());
                TextField preview = idPreview(newWindows.get(0).getScene().getRoot());
                assertEquals("8", preview.getText());
                assertFalse(preview.isEditable());
            } finally {
                List.copyOf(Window.getWindows()).stream()
                        .filter(window -> !windowsBefore.contains(window))
                        .forEach(Window::hide);
                stage.close();
            }
        });
    }

    @Test
    void validatesMandatoryFieldsAndKeepsWindowOpenOnRepositoryFailure() throws Exception {
        onJavaFxThread(() -> {
            FakeEmployeeRepository repository = new FakeEmployeeRepository();
            FXMLLoader loader = loadScreen("AddEmployee");
            AddEmployeeController form = loader.getController();
            form.setEmployeeRepository(repository);
            Parent root = loader.getRoot();
            fillForm(form, root);
            ButtonBase submit = (ButtonBase) root.lookup("#AddEmployeeButton");

            List<TextField> mandatoryFields = List.of(
                    form.getEmployee_name(), form.getEmployee_department(), form.getEmployee_designation(),
                    form.getEmployee_contact(), form.getEmployee_email(), form.getEmployee_username(),
                    form.getEmployee_password()
            );
            for (TextField field : mandatoryFields) {
                String value = field.getText();
                field.setText("   ");
                submit.fire();
                assertEquals("Veuillez remplir tous les champs correctement.", form.errorMsg.getText());
                assertEquals(0, repository.addAttempts);
                field.setText(value);
            }
            genderBox(root).getSelectionModel().clearSelection();
            submit.fire();
            assertEquals(0, repository.addAttempts);
            genderBox(root).getSelectionModel().select("Masculin");

            Stage stage = new Stage();
            stage.setScene(new Scene(root));
            try {
                stage.show();
                repository.failOnAdd = true;
                submit.fire();
                assertEquals(1, repository.addAttempts);
                assertTrue(repository.employees.isEmpty());
                assertTrue(stage.isShowing());
                assertEquals("Impossible d'ajouter l'employé.", form.errorMsg.getText());
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void savesEnteredUsernameAndClosesAfterConfirmation() throws Exception {
        onJavaFxThread(() -> {
            FakeEmployeeRepository repository = new FakeEmployeeRepository();
            FXMLLoader loader = loadScreen("AddEmployee");
            AddEmployeeController form = loader.getController();
            form.setEmployeeRepository(repository);
            Parent root = loader.getRoot();
            fillForm(form, root);

            Stage stage = new Stage();
            stage.setScene(new Scene(root));
            try {
                stage.show();
                Platform.runLater(() -> List.copyOf(Window.getWindows()).stream()
                        .filter(window -> window instanceof Stage dialog && "Confirmation".equals(dialog.getTitle()))
                        .forEach(Window::hide));
                ((ButtonBase) root.lookup("#AddEmployeeButton")).fire();
                assertEquals(1, repository.employees.size());
                assertEquals("New employee", repository.employees.get(0).getEmpName());
                assertEquals("employee.login", repository.username);
                assertEquals("Masculin", repository.gender);
                assertEquals("synthetic-test-password", repository.password);
                assertFalse(stage.isShowing());
            } finally {
                stage.close();
            }
        });
    }

    private static FXMLLoader loadScreen(String name) throws IOException {
        FXMLLoader loader = new FXMLLoader(EmployeeScreensTest.class.getResource("../views/" + name + ".fxml"));
        loader.load();
        return loader;
    }

    private static TextField idPreview(Parent root) {
        return (TextField) root.lookup("#employee_id");
    }

    private static void fillForm(AddEmployeeController form, Parent root) {
        form.getEmployee_name().setText("New employee");
        form.getEmployee_department().setText("Support");
        form.getEmployee_designation().setText("Lead");
        form.getEmployee_contact().setText("123");
        form.getEmployee_email().setText("new@example.test");
        form.getEmployee_username().setText("employee.login");
        form.getEmployee_password().setText("synthetic-test-password");
        genderBox(root).getSelectionModel().select("Masculin");
    }

    @SuppressWarnings("unchecked")
    private static ComboBox<String> genderBox(Parent root) {
        return (ComboBox<String>) root.lookup("#boxEmpGender");
    }

    private static final class FakeEmployeeRepository implements EmployeeRepository {
        private final List<Employee> employees = new ArrayList<>();
        private boolean failOnAdd;
        private int addAttempts;
        private String username;
        private String gender;
        private String password;

        @Override
        public List<Employee> findAll() {
            return List.copyOf(employees);
        }

        @Override
        public int suggestNextId() {
            return 8;
        }

        @Override
        public void add(Employee employee, String gender, String username, String password) {
            addAttempts++;
            if (failOnAdd) {
                throw new IllegalStateException("Simulated creation failure");
            }
            employees.add(employee);
            this.gender = gender;
            this.username = username;
            this.password = password;
        }
    }
}
