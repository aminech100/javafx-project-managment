package App.presentation.controllers;

import App.dao.entities.Client;
import App.services.ProjectManagementFacade;
import App.dao.entities.Employee;
import App.dao.entities.Task;
import App.dao.repositories.ClientRepository;
import App.dao.repositories.EmployeeRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TablePosition;
import javafx.scene.control.TextField;
import javafx.scene.paint.Color;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.FutureTask;

import static App.presentation.controllers.JavaFxTestSupport.onJavaFxThread;
import static org.junit.jupiter.api.Assertions.*;

class TaskScreensTest {
    private static final LocalDate DATE = LocalDate.of(2026, 2, 10);
    private static final Employee ASSIGNEE =
            new Employee("57", "Employee - North", "Support", "Lead", "123", "a@example.test");
    static final EmployeeRepository EMPLOYEES = new EmployeeRepository() {
        @Override public List<Employee> findAll() { return List.of(ASSIGNEE); }
        @Override public int suggestNextId() { throw new UnsupportedOperationException(); }
        @Override public void add(Employee employee, String gender, String username, String password) {
            throw new UnsupportedOperationException();
        }
    };
    static final TaskRepository TASKS = new FakeTaskRepository();
    private static final ClientRepository CLIENTS = new ClientRepository() {
        @Override public List<Client> findAll() { return List.of(); }
        @Override public int suggestNextId() { throw new UnsupportedOperationException(); }
        @Override public void add(Client client) { throw new UnsupportedOperationException(); }
    };

    @Test
    void progressAndDeleteUsePersistedProjectForSameNameAcrossProjects() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeTaskRepository();
            ProjectDetailController detail = detail(repository, "ADMIN_AUTH");
            showProject(detail, 11);
            detail.getTableData();
            detail.getProjectID().setText("12");
            editProgress(detail, 0, "75%");
            assertEquals("75%", repository.first.getTaskProgress());
            assertEquals("0%", repository.second.getTaskProgress());

            showProject(detail, 12);
            detail.getTableData();
            deleteSelected(detail);
            assertTrue(detail.tableview.getItems().isEmpty());
            assertEquals(List.of("11:Shared", "12:Shared"), repository.mutations);
            assertEquals(List.of(11, 12), repository.listReads);
        });
    }

    @Test
    void ambiguousMissingAndFailedMutationsKeepRowsAndProgressUnchanged() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeTaskRepository();
            repository.duplicate = true;
            ProjectDetailController detail = detail(repository, "ADMIN_AUTH");
            showProject(detail, 11);
            detail.getTableData();

            editProgress(detail, 0, "30%");
            deleteSelected(detail);
            assertTrue(detail.invalid_date_label.getText().contains("Plusieurs"));
            assertEquals("0%", repository.first.getTaskProgress());
            assertEquals(2, detail.tableview.getItems().size());

            repository.duplicate = false;
            repository.missing = true;
            editProgress(detail, 0, "40%");
            deleteSelected(detail);
            assertTrue(detail.invalid_date_label.getText().contains("introuvable"));
            assertEquals("0%", repository.first.getTaskProgress());
            assertEquals(2, detail.tableview.getItems().size());

            repository.missing = false;
            repository.fail = true;
            editProgress(detail, 0, "50%");
            deleteSelected(detail);
            assertTrue(detail.invalid_date_label.getText().contains("Impossible"));
            assertEquals("0%", repository.first.getTaskProgress());
            assertEquals(2, detail.tableview.getItems().size());
            assertEquals(6, repository.mutations.size());
        });
    }

    @Test
    void addTaskValidatesAndKeepsWindowOpenOnDuplicateOrFailure() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeTaskRepository();
            FXMLLoader loader = load("addtask");
            AddtaskController form = loader.getController();
            form.openProject(12, "Project 12",
                    new ProjectManagementFacade(new FakeProjectRepository(), EMPLOYEES, CLIENTS, repository), repository);
            var fields = loader.getNamespace();
            ButtonBase submit = (ButtonBase) fields.get("AddTaskButton");
            Stage stage = new Stage();
            try {
                stage.setScene(new Scene(loader.getRoot()));
                stage.show();
                submit.fire();
                assertTrue(stage.isShowing());
                assertTrue(repository.created.isEmpty());

                ((DatePicker) fields.get("task_start_date")).setValue(DATE);
                ((DatePicker) fields.get("task_end_date")).setValue(DATE);
                ((TextField) fields.get("Task_name")).setText("New task");
                submit.fire();
                assertTrue(((Label) fields.get("invalid_date_label")).getText().contains("employé"));
                assertTrue(repository.created.isEmpty());

                ((ChoiceBox<?>) fields.get("employeeAssigned")).getSelectionModel().selectFirst();
                ((ChoiceBox<?>) fields.get("dependency")).getSelectionModel().selectFirst();
                ((ColorPicker) fields.get("task_color")).setValue(Color.BLUE);
                repository.duplicate = true;
                submit.fire();
                assertTrue(stage.isShowing());
                assertTrue(((Label) fields.get("invalid_date_label")).getText().contains("déjà"));
                repository.duplicate = false;
                repository.fail = true;
                submit.fire();
                assertTrue(stage.isShowing());
                assertFalse(form.wasCreated());

                repository.fail = false;
                submit.fire();
                assertFalse(stage.isShowing());
                assertTrue(form.wasCreated());
                assertEquals(List.of(12), repository.dependencyReads);
                assertEquals(List.of(new TaskRepository.NewTask(12, "New task", DATE, DATE, 1,
                        Color.BLUE.toString(), "Dependency 12", 57)), repository.created);
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void detailInjectsScopedDependenciesAndEmployeeChoicesIntoModal() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeTaskRepository();
            FXMLLoader loader = load("projectdetail");
            ProjectDetailController detail = loader.getController();
            var projects = new FakeProjectRepository();
            detail.setRepositories(projects, CLIENTS, repository, EMPLOYEES);
            detail.setFacade(new ProjectManagementFacade(projects, EMPLOYEES, CLIENTS, repository));
            detail.setUserRole("ADMIN_AUTH");
            ButtonBase add = (ButtonBase) loader.getNamespace().get("btnAddTask");
            detail.openNewProject();
            add.fire();
            assertTrue(repository.dependencyReads.isEmpty());
            showProject(detail, 12);

            FutureTask<Void> inspectModal = new FutureTask<>(() -> {
                Stage modal = Window.getWindows().stream()
                        .filter(window -> window instanceof Stage stage && "Ajouter une tâche".equals(stage.getTitle()))
                        .map(Stage.class::cast).findFirst().orElseThrow();
                try {
                    var root = modal.getScene().getRoot();
                    assertEquals("12", ((TextField) root.lookup("#TaskProjectID")).getText());
                    assertEquals(List.of("Dependency 12"), ((ChoiceBox<?>) root.lookup("#dependency")).getItems());
                    assertEquals(List.of(ASSIGNEE), ((ChoiceBox<?>) root.lookup("#employeeAssigned")).getItems());
                } finally {
                    modal.close();
                }
                return null;
            });
            Platform.runLater(inspectModal);
            add.fire();
            assertTrue(inspectModal.isDone());
            inspectModal.get();
            assertEquals(List.of(12), repository.dependencyReads);
        });
    }

    @Test
    void employeeCannotMutateTasksButCanOpenProjectScopedGantt() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeTaskRepository();
            FXMLLoader loader = load("projectdetail");
            ProjectDetailController detail = loader.getController();
            var projects = new FakeProjectRepository();
            detail.setRepositories(projects, CLIENTS, repository, EMPLOYEES);
            detail.setFacade(new ProjectManagementFacade(projects, EMPLOYEES, CLIENTS, repository));
            detail.setUserRole("EMPLOYEE_AUTH");
            showProject(detail, 12);
            detail.getTableData();
            editProgress(detail, 0, "60%");
            deleteSelected(detail);
            assertFalse(detail.tableview.isEditable());
            assertTrue(((ButtonBase) loader.getNamespace().get("btnAddTask")).isDisabled());
            assertEquals("0%", repository.second.getTaskProgress());
            assertTrue(repository.mutations.isEmpty());

            Stage stage = new Stage();
            try {
                stage.setScene(new Scene(loader.getRoot()));
                detail.GanttChartButton.fire();
                assertEquals(List.of(12), repository.ganttReads);
                assertInstanceOf(App.chart.GanttChartController.class, stage.getScene().getRoot());
            } finally {
                stage.close();
            }
        });
    }

    private static ProjectDetailController detail(TaskRepository repository, String role) throws IOException {
        ProjectDetailController controller = load("projectdetail").getController();
        var projects = new FakeProjectRepository();
        controller.setRepositories(projects, CLIENTS, repository, EMPLOYEES);
        controller.setFacade(new ProjectManagementFacade(projects, EMPLOYEES, CLIENTS, repository));
        controller.setUserRole(role);
        return controller;
    }

    private static FXMLLoader load(String screen) throws IOException {
        FXMLLoader loader = new FXMLLoader(TaskScreensTest.class.getResource("../views/" + screen + ".fxml"));
        loader.load();
        return loader;
    }

    private static void showProject(ProjectDetailController controller, int id) {
        controller.showExistingProject(new ProjectRepository.ProjectSummary(
                new ProjectRepository.ProjectOverview(id, "Project " + id, DATE, DATE.plusDays(2), 3), 1, "Client"));
    }

    private static void editProgress(ProjectDetailController controller, int row, String progress) {
        controller.onEditProgress(new TableColumn.CellEditEvent<>(controller.tableview,
                new TablePosition<>(controller.tableview, row, controller.TaskProgress),
                TableColumn.editCommitEvent(), progress));
    }

    private static void deleteSelected(ProjectDetailController controller) {
        controller.tableview.getSelectionModel().selectFirst();
        controller.DeleteTaskHandle(new ActionEvent(controller.DeleteTaskButton, controller.DeleteTaskButton));
    }

    private static final class FakeTaskRepository implements TaskRepository {
        private final Task first = new Task.Builder("Shared").taskProgress("0%").build();
        private final Task second = new Task.Builder("Shared").taskProgress("0%").build();
        private final List<Integer> listReads = new ArrayList<>();
        private final List<Integer> dependencyReads = new ArrayList<>();
        private final List<Integer> ganttReads = new ArrayList<>();
        private final List<String> mutations = new ArrayList<>();
        private final List<NewTask> created = new ArrayList<>();
        private boolean duplicate;
        private boolean missing;
        private boolean fail;

        @Override
        public List<Task> findByProjectId(int projectId) {
            listReads.add(projectId);
            return switch (projectId) {
                case 11 -> duplicate ? List.of(first, new Task.Builder("Shared").build()) : List.of(first);
                case 12 -> List.of(second);
                default -> List.of();
            };
        }

        @Override
        public List<String> findDependencyNamesByProjectId(int projectId) {
            dependencyReads.add(projectId);
            return List.of("Dependency " + projectId);
        }

        @Override
        public List<GanttTask> findGanttTasksByProjectId(int projectId) {
            ganttReads.add(projectId);
            return List.of(new GanttTask("Shared", DATE, DATE.plusDays(1), Color.BLUE.toString()));
        }

        @Override public AssignmentResult assignEmployee(int projectId, String taskName, int employeeId) {
            throw new AssertionError("Unexpected assignment");
        }
        @Override
        public CreateResult add(NewTask task) {
            failIfNeeded();
            if (duplicate) {
                return CreateResult.DUPLICATE_NAME;
            }
            created.add(task);
            return CreateResult.CREATED;
        }

        @Override
        public MutationResult updateProgress(int projectId, String taskName, String progress) {
            return mutation(projectId, taskName);
        }

        @Override
        public MutationResult delete(int projectId, String taskName) {
            return mutation(projectId, taskName);
        }

        private MutationResult mutation(int projectId, String name) {
            mutations.add(projectId + ":" + name);
            failIfNeeded();
            if (duplicate) {
                return MutationResult.AMBIGUOUS;
            }
            return missing ? MutationResult.NOT_FOUND : MutationResult.APPLIED;
        }

        private void failIfNeeded() {
            if (fail) {
                throw new IllegalStateException("Simulated persistence failure");
            }
        }
    }

    private static final class FakeProjectRepository implements ProjectRepository {
        @Override public List<ProjectOverview> findActiveForAdmin() { return List.of(); }
        @Override public List<ProjectOverview> findAssignedForEmployee(int employeeId) { return List.of(); }
        @Override public List<ProjectSummary> findAllSummariesForAdmin() { return List.of(); }
        @Override public List<ProjectSummary> findSummariesForEmployee(int employeeId) { return List.of(); }
        @Override public Optional<ProjectDates> findDatesById(int projectId) {
            return Optional.of(new ProjectDates(DATE, DATE.plusDays(2)));
        }
        @Override public int suggestNextId() { return 11; }
        @Override public CreationResult addWithTasks(NewProject project, List<TaskRepository.NewTask> tasks) {
            throw new AssertionError("Unexpected aggregate creation");
        }
        @Override public void add(NewProject project) { throw new UnsupportedOperationException(); }
    }
}
