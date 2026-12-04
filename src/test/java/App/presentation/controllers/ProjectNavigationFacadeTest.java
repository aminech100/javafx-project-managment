package App.presentation.controllers;

import App.IntroPageAdmin;
import App.IntroPageEmployee;
import App.chart.GanttChartController;
import App.dao.entities.Client;
import App.dao.entities.Employee;
import App.dao.entities.Task;
import App.dao.repositories.ClientRepository;
import App.dao.repositories.EmployeeRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import App.services.ProjectManagementFacade;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Accordion;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.FutureTask;

import static App.presentation.controllers.JavaFxTestSupport.onJavaFxThread;
import static org.junit.jupiter.api.Assertions.*;

class ProjectNavigationFacadeTest {
    private static final LocalDate DATE = LocalDate.of(2026, 12, 1);

    @Test
    void adminRoutesReuseFacadeThroughSummaryDetailModalNewProjectAndHome() throws Exception {
        onJavaFxThread(() -> {
            var fixture = new Fixture();
            FXMLLoader loader = dashboard(fixture, true);
            IntroPageAdmin admin = loader.getController();
            admin.setUserRole("ADMIN_AUTH");
            admin.setAdminId(51);
            assertSame(fixture.facade, facadeOf(admin));
            assertEquals(1, fixture.facade.dashboardLoads);
            Stage stage = show(loader.getRoot());
            try {
                admin.allProjectsBtn.fire();
                button(stage, "allproject").fire();
                assertEquals(2, fixture.facade.summaryLoads);
                openExistingProject(stage);
                assertEquals(List.of(7), fixture.taskReads);

                FutureTask<Void> inspectModal = new FutureTask<>(() -> {
                    Stage modal = Window.getWindows().stream()
                            .filter(window -> window instanceof Stage candidate
                                    && "Ajouter une t\u00e2che".equals(candidate.getTitle()))
                            .map(Stage.class::cast).findFirst().orElseThrow();
                    try {
                        Parent root = modal.getScene().getRoot();
                        assertEquals("7", ((TextField) root.lookup("#TaskProjectID")).getText());
                        assertEquals(List.of("Dependency"), ((ChoiceBox<?>) root.lookup("#dependency")).getItems());
                        assertEquals(fixture.employees, ((ChoiceBox<?>) root.lookup("#employeeAssigned")).getItems());
                        assertEquals(List.of(7), fixture.facade.taskProjects);
                    } finally {
                        modal.close();
                    }
                    return null;
                });
                Platform.runLater(inspectModal);
                button(stage, "btnAddTask").fire();
                assertTrue(inspectModal.isDone());
                inspectModal.get();

                button(stage, "allproject").fire();
                assertEquals(3, fixture.facade.summaryLoads);
                openExistingProject(stage);
                button(stage, "btnProjectDetail").fire();
                assertEquals(1, fixture.facade.newProjectLoads);
                assertEquals("73", ((TextField) stage.getScene().getRoot().lookup("#ProjectID")).getText());
                assertEquals(fixture.clients, ((ChoiceBox<?>) stage.getScene().getRoot()
                        .lookup("#projectClient")).getItems());

                button(stage, "allproject").fire();
                openExistingProject(stage);
                button(stage, "homeBackBtn").fire();
                assertEquals(2, fixture.facade.dashboardLoads);
                button(stage, "allProjectsBtn").fire();
                assertEquals(5, fixture.facade.summaryLoads);
                assertEquals("ADMIN_AUTH", fixture.facade.lastRole);
                assertEquals(0, fixture.writes);
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void employeeRoutesReuseFacadeAndEmployeeIdAndKeepDetailsReadOnly() throws Exception {
        onJavaFxThread(() -> {
            var fixture = new Fixture();
            FXMLLoader loader = dashboard(fixture, false);
            IntroPageEmployee employee = loader.getController();
            employee.setUserRole("EMPLOYEE_AUTH");
            employee.setEmployeeId(41);
            employee.getProjectTableData();
            assertSame(fixture.facade, facadeOf(employee));
            Stage stage = show(loader.getRoot());
            try {
                employee.allProjectsBtn.fire();
                assertEquals("EMPLOYEE_AUTH", fixture.facade.lastRole);
                assertEquals(41, fixture.facade.lastEmployeeId);
                openExistingProject(stage);
                Parent detail = stage.getScene().getRoot();
                assertTrue(button(stage, "btnAddTask").isDisabled());
                assertTrue(button(stage, "DeleteTaskButton").isDisabled());
                assertFalse(((javafx.scene.control.TableView<?>) detail.lookup("#tableview")).isEditable());
                button(stage, "homeBackBtn").fire();
                button(stage, "allProjectsBtn").fire();
                assertEquals(2, fixture.facade.summaryLoads);
                assertEquals(41, fixture.facade.lastEmployeeId);
                assertEquals(List.of(41, 41), fixture.employeeDashboardIds);
                assertEquals(0, fixture.facade.dashboardLoads);
                assertEquals(0, fixture.writes);
            } finally {
                stage.close();
            }
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"ID", "CLIENTS"})
    void newProjectFailureKeepsEarlierIdAndExistingMessage(String failedStep) throws Exception {
        onJavaFxThread(() -> {
            var fixture = new Fixture();
            fixture.failedStep = failedStep;
            FXMLLoader loader = detail(fixture, false);
            ProjectDetailController controller = loader.getController();
            controller.setProjectID("previous");
            controller.openNewProject();
            assertEquals(failedStep.equals("CLIENTS") ? "73" : "previous", controller.getProjectID().getText());
            assertTrue(controller.projectClient.getItems().isEmpty());
            assertEquals("Impossible de pr\u00e9parer le nouveau projet.", controller.invalid_date_label.getText());
            assertEquals(failedStep.equals("CLIENTS") ? List.of("ID", "CLIENTS") : List.of("ID"), fixture.reads);
            assertEquals(0, fixture.writes);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"DEPENDENCIES:7", "EMPLOYEES"})
    void taskPreparationFailureRetainsDependenciesAndDisablesSubmission(String failedStep) throws Exception {
        onJavaFxThread(() -> {
            var fixture = new Fixture();
            fixture.failedStep = failedStep;
            FXMLLoader loader = load("addtask");
            AddtaskController controller = loader.getController();
            controller.openProject(7, "Project", fixture.facade, fixture.tasks);
            var fields = loader.getNamespace();
            assertSame(fixture.facade, facadeOf(controller));
            assertEquals(failedStep.equals("EMPLOYEES") ? List.of("Dependency") : List.of(),
                    ((ChoiceBox<?>) fields.get("dependency")).getItems());
            assertTrue(((ChoiceBox<?>) fields.get("employeeAssigned")).getItems().isEmpty());
            assertTrue(((ButtonBase) fields.get("AddTaskButton")).isDisabled());
            assertEquals("Impossible de charger les d\u00e9pendances ou les employ\u00e9s.",
                    ((Label) fields.get("invalid_date_label")).getText());
            assertEquals(failedStep.equals("EMPLOYEES") ? List.of("DEPENDENCIES:7", "EMPLOYEES")
                    : List.of("DEPENDENCIES:7"), fixture.reads);
            assertEquals(0, fixture.writes);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"DATES:7", "MISSING", "GANTT:7", "COLOR"})
    void ganttFailuresPreserveMessagesAndLeaveTheDetailSceneVisible(String failedStep) throws Exception {
        onJavaFxThread(() -> {
            var fixture = new Fixture();
            fixture.failedStep = failedStep;
            FXMLLoader loader = detail(fixture, true);
            ProjectDetailController controller = loader.getController();
            controller.getProjectID().setText("999");
            fixture.reads.clear();
            Stage stage = show(loader.getRoot());
            try {
                controller.GanttChartButton.fire();
                assertSame(loader.getRoot(), stage.getScene().getRoot());
                String expected = switch (failedStep) {
                    case "DATES:7" -> "Impossible de charger les dates du projet.";
                    case "MISSING" -> "Dates du projet introuvables.";
                    default -> "Impossible de charger les t\u00e2ches du diagramme.";
                };
                assertEquals(expected, controller.invalid_date_label.getText());
                assertEquals(List.of(7), fixture.facade.ganttProjects);
                assertEquals(failedStep.equals("DATES:7") || failedStep.equals("MISSING")
                        ? List.of("DATES:7") : List.of("DATES:7", "GANTT:7"), fixture.reads);
                assertEquals(0, fixture.writes);
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void successfulGanttUsesPersistedProjectAndPreservesChartRendering() throws Exception {
        onJavaFxThread(() -> {
            var fixture = new Fixture();
            FXMLLoader loader = detail(fixture, true);
            ProjectDetailController controller = loader.getController();
            controller.setUserRole("EMPLOYEE_AUTH");
            controller.getProjectID().setText("999");
            Stage stage = show(loader.getRoot());
            try {
                controller.GanttChartButton.fire();
                var chart = assertInstanceOf(GanttChartController.class, stage.getScene().getRoot());
                assertEquals("Project", chart.getTitle());
                assertFalse(chart.getData().isEmpty());
                assertEquals(List.of(7), fixture.facade.ganttProjects);
                assertEquals(0, fixture.writes);
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void suggestedIdDoesNotPermitOpeningTaskModalBeforePersistence() throws Exception {
        onJavaFxThread(() -> {
            var fixture = new Fixture();
            FXMLLoader loader = detail(fixture, false);
            ProjectDetailController controller = loader.getController();
            controller.openNewProject();
            assertEquals("73", controller.getProjectID().getText());
            controller.getProjectID().setText("7");
            Stage stage = show(loader.getRoot());
            try {
                button(stage, "btnAddTask").fire();
                assertTrue(fixture.facade.taskProjects.isEmpty());
                assertEquals("Enregistrez le projet avant d'ajouter une t\u00e2che.",
                        controller.invalid_date_label.getText());
                assertEquals(0, fixture.writes);
            } finally {
                stage.close();
            }
        });
    }

    private static FXMLLoader dashboard(Fixture fixture, boolean admin) throws Exception {
        FXMLLoader loader = new FXMLLoader(ProjectNavigationFacadeTest.class.getResource(
                "../views/" + (admin ? "intropageadmin.fxml" : "intropageemployee.fxml")));
        loader.setControllerFactory(type -> admin
                ? new IntroPageAdmin(fixture.projects, fixture.clientsRepository, fixture.tasks,
                        fixture.employeeRepository, fixture.facade)
                : new IntroPageEmployee(fixture.projects, fixture.clientsRepository, fixture.tasks,
                        fixture.employeeRepository, fixture.facade));
        loader.load();
        return loader;
    }

    private static FXMLLoader detail(Fixture fixture, boolean existing) throws Exception {
        FXMLLoader loader = load("projectdetail");
        ProjectDetailController controller = loader.getController();
        controller.setRepositories(fixture.projects, fixture.clientsRepository, fixture.tasks, fixture.employeeRepository);
        controller.setFacade(fixture.facade);
        controller.setUserRole("ADMIN_AUTH");
        controller.setAdminId(51);
        if (existing) {
            controller.showExistingProject(fixture.summary);
            controller.getTableData();
        }
        return loader;
    }

    private static FXMLLoader load(String view) throws Exception {
        FXMLLoader loader = new FXMLLoader(ProjectNavigationFacadeTest.class.getResource("../views/" + view + ".fxml"));
        loader.load();
        return loader;
    }

    private static Stage show(Parent root) {
        Stage stage = new Stage();
        stage.setScene(new Scene(root));
        stage.show();
        return stage;
    }

    private static ButtonBase button(Stage stage, String id) {
        return (ButtonBase) stage.getScene().getRoot().lookup("#" + id);
    }

    private static void openExistingProject(Stage stage) {
        Accordion accordion = (Accordion) stage.getScene().getRoot().lookup("#accordion");
        var pane = accordion.getPanes().get(0);
        pane.setExpanded(true);
        stage.getScene().getRoot().applyCss();
        VBox content = (VBox) pane.getContent();
        ((ButtonBase) content.getChildren().get(content.getChildren().size() - 1)).fire();
    }

    private static Object facadeOf(Object controller) throws Exception {
        var field = controller.getClass().getDeclaredField("facade");
        field.setAccessible(true);
        return field.get(controller);
    }

    private static final class TrackingFacade extends ProjectManagementFacade {
        int dashboardLoads;
        int summaryLoads;
        int newProjectLoads;
        String lastRole;
        int lastEmployeeId;
        final List<Integer> taskProjects = new ArrayList<>();
        final List<Integer> ganttProjects = new ArrayList<>();

        TrackingFacade(ProjectRepository projects, EmployeeRepository employees, ClientRepository clients,
                       TaskRepository tasks) {
            super(projects, employees, clients, tasks);
        }

        @Override public DashboardOverview getDashboardOverview() {
            dashboardLoads++;
            return super.getDashboardOverview();
        }

        @Override public List<ProjectRepository.ProjectSummary> getProjectSummaries(String role, int employeeId) {
            summaryLoads++;
            lastRole = role;
            lastEmployeeId = employeeId;
            return super.getProjectSummaries(role, employeeId);
        }

        @Override public NewProjectOptions prepareNewProject() {
            newProjectLoads++;
            return super.prepareNewProject();
        }

        @Override public TaskFormOptions prepareTaskForm(int projectId) {
            taskProjects.add(projectId);
            return super.prepareTaskForm(projectId);
        }

        @Override public GanttData getProjectGanttData(int projectId) {
            ganttProjects.add(projectId);
            return super.getProjectGanttData(projectId);
        }
    }

    private static final class Fixture {
        final ProjectRepository.ProjectOverview overview =
                new ProjectRepository.ProjectOverview(7, "Project", DATE, DATE.plusDays(2), 3);
        final ProjectRepository.ProjectSummary summary = new ProjectRepository.ProjectSummary(overview, 5, "Client");
        final List<Client> clients = List.of(new Client("5", "Client", "Contact"));
        final List<Employee> employees = List.of(new Employee("41", "Employee", "Developer"));
        final List<String> reads = new ArrayList<>();
        final List<Integer> taskReads = new ArrayList<>();
        final List<Integer> employeeDashboardIds = new ArrayList<>();
        String failedStep;
        int writes;

        final ProjectRepository projects = new ProjectRepository() {
            @Override public List<ProjectOverview> findActiveForAdmin() { read("ACTIVE"); return List.of(overview); }
            @Override public List<ProjectOverview> findAssignedForEmployee(int id) {
                employeeDashboardIds.add(id);
                return List.of(overview);
            }
            @Override public List<ProjectSummary> findAllSummariesForAdmin() {
                read("ADMIN_SUMMARIES"); return List.of(summary);
            }
            @Override public List<ProjectSummary> findSummariesForEmployee(int id) {
                read("EMPLOYEE_SUMMARIES:" + id); return List.of(summary);
            }
            @Override public Optional<ProjectDates> findDatesById(int id) {
                read("DATES:" + id);
                return "MISSING".equals(failedStep) ? Optional.empty()
                        : Optional.of(new ProjectDates(DATE, DATE.plusDays(2)));
            }
            @Override public int suggestNextId() { read("ID"); return 73; }
            @Override public CreationResult addWithTasks(NewProject project, List<TaskRepository.NewTask> tasks) {
                throw new AssertionError("Unexpected aggregate creation");
            }
            @Override public void add(NewProject project) { writes++; }
        };

        final ClientRepository clientsRepository = new ClientRepository() {
            @Override public List<Client> findAll() { read("CLIENTS"); return clients; }
            @Override public int suggestNextId() { throw new AssertionError("Unexpected operation"); }
            @Override public void add(Client client) { writes++; }
        };

        final EmployeeRepository employeeRepository = new EmployeeRepository() {
            @Override public List<Employee> findAll() { read("EMPLOYEES"); return employees; }
            @Override public int suggestNextId() { throw new AssertionError("Unexpected operation"); }
            @Override public void add(Employee employee, String gender, String username, String password) { writes++; }
        };

        final TaskRepository tasks = new TaskRepository() {
            @Override public List<Task> findByProjectId(int id) {
                taskReads.add(id);
                return List.of(new Task.Builder("Task").taskProgress("0%").build());
            }
            @Override public List<String> findDependencyNamesByProjectId(int id) {
                read("DEPENDENCIES:" + id); return List.of("Dependency");
            }
            @Override public List<GanttTask> findGanttTasksByProjectId(int id) {
                read("GANTT:" + id);
                return List.of(new GanttTask("Task", DATE, DATE.plusDays(1),
                        "COLOR".equals(failedStep) ? "invalid-color" : "#000000"));
            }
            @Override public AssignmentResult assignEmployee(int projectId, String taskName, int employeeId) {
                throw new AssertionError("Unexpected assignment");
            }
            @Override public CreateResult add(NewTask task) { writes++; return CreateResult.CREATED; }
            @Override public MutationResult updateProgress(int id, String name, String progress) {
                writes++; return MutationResult.APPLIED;
            }
            @Override public MutationResult delete(int id, String name) { writes++; return MutationResult.APPLIED; }
        };

        final TrackingFacade facade = new TrackingFacade(projects, employeeRepository, clientsRepository, tasks);

        private void read(String step) {
            reads.add(step);
            if (step.equals(failedStep)) {
                throw new IllegalStateException("Simulated failure");
            }
        }
    }
}
