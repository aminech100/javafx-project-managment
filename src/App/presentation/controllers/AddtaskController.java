package App.presentation.controllers;

import App.dao.entities.Employee;
import App.services.ProjectManagementFacade;
import App.dao.repositories.TaskRepository;
import App.dao.repositories.TaskRepository.CreateResult;
import App.dao.repositories.TaskRepository.NewTask;
import com.jfoenix.controls.JFXButton;
import com.jfoenix.controls.JFXColorPicker;
import com.jfoenix.controls.JFXDatePicker;
import com.jfoenix.controls.JFXTextField;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.net.URL;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.ResourceBundle;

public class AddtaskController implements Initializable {
    @FXML private JFXTextField TaskProjectName;
    @FXML private JFXTextField TaskProjectID;
    @FXML private JFXTextField Task_name;
    @FXML private JFXDatePicker task_start_date;
    @FXML private JFXDatePicker task_end_date;
    @FXML private JFXColorPicker task_color;
    @FXML private Label invalid_date_label;
    @FXML private ChoiceBox<String> dependency;
    @FXML private ChoiceBox<Employee> employeeAssigned;
    @FXML private JFXButton AddTaskButton;

    private ProjectManagementFacade facade;
    private TaskRepository taskRepository;
    private int projectId;
    private boolean created;

    public void openProject(int projectId, String projectName, ProjectManagementFacade facade, TaskRepository tasks) {
        if (projectId <= 0) {
            throw new IllegalArgumentException("A persisted project ID is required");
        }
        this.projectId = projectId;
        taskRepository = Objects.requireNonNull(tasks);
        this.facade = Objects.requireNonNull(facade);
        TaskProjectID.setText(Integer.toString(projectId));
        TaskProjectName.setText(projectName);
        var options = facade.prepareTaskForm(projectId);
        options.dependencies().ifPresent(names -> dependency.getItems().setAll(names));
        options.employees().ifPresent(employees -> employeeAssigned.getItems().setAll(employees));
        if (options.dependencies().isEmpty() || options.employees().isEmpty()) {
            AddTaskButton.setDisable(true);
            showError("Impossible de charger les dépendances ou les employés.");
        }
    }

    public boolean wasCreated() {
        return created;
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        employeeAssigned.setConverter(new StringConverter<>() {
            @Override
            public String toString(Employee employee) {
                return employee == null ? "" : employee.getEmpId() + " - " + employee.getEmpName();
            }

            @Override
            public Employee fromString(String text) {
                return null;
            }
        });
    }

    @FXML
    private void onDateChange(ActionEvent event) {
        String error = dateError();
        if (error == null || task_start_date.getValue() != null && task_end_date.getValue() == null) {
            invalid_date_label.setVisible(false);
        } else {
            showError(error);
        }
    }

    @FXML
    private void AddTaskDetail(ActionEvent event) {
        if (event.getSource() != AddTaskButton || created) {
            return;
        }
        if (projectId <= 0) {
            showError("Enregistrez le projet avant d'ajouter une tâche.");
            return;
        }
        String error = dateError();
        if (error != null) {
            showError(error);
            return;
        }
        String name = Task_name.getText();
        if (name == null || name.isBlank() || name.length() > 500) {
            showError("Saisissez un nom de tâche valide.");
            return;
        }
        Employee employee = employeeAssigned.getValue();
        if (employee == null) {
            showError("Un employé doit être sélectionné.");
            return;
        }
        if (task_color.getValue() == null) {
            showError("Sélectionnez une couleur.");
            return;
        }
        LocalDate start = task_start_date.getValue();
        LocalDate end = task_end_date.getValue();
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        if (days > Integer.MAX_VALUE) {
            showError("Durée de la tâche invalide.");
            return;
        }

        NewTask task;
        try {
            task = new NewTask(projectId, name, start, end, (int) days,
                    task_color.getValue().toString(), Objects.toString(dependency.getValue(), ""),
                    Integer.parseInt(employee.getEmpId()));
            if (taskRepository.add(task) == CreateResult.DUPLICATE_NAME) {
                showError("Ce nom de tâche est déjà utilisé dans ce projet.");
                return;
            }
        } catch (IllegalStateException | IllegalArgumentException e) {
            showError("Impossible d'ajouter la tâche.");
            return;
        }

        created = true;
        TaskNotifications.publish("TASK_ADDED", task);
        Stage stage = (Stage) AddTaskButton.getScene().getWindow();
        stage.close();
    }

    private String dateError() {
        LocalDate start = task_start_date.getValue();
        LocalDate end = task_end_date.getValue();
        if (start == null) {
            return "Date de début non définie";
        }
        if (end == null) {
            return "Date de fin non définie";
        }
        return end.isBefore(start) ? "Date de fin doit être supérieure à la date de début" : null;
    }

    private void showError(String message) {
        invalid_date_label.setText(message);
        invalid_date_label.setVisible(true);
    }
}
