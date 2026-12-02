package App.presentation.controllers;

import App.IntroPageAdmin;
import App.IntroPageEmployee;
import App.dao.entities.Client;
import App.services.ProjectManagementFacade;
import App.dao.repositories.ClientRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import App.dao.repositories.ProjectRepository.NewProject;
import App.dao.repositories.ProjectRepository.ProjectOverview;
import App.dao.repositories.ProjectRepository.ProjectSummary;
import javafx.event.ActionEvent;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Accordion;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.TitledPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static App.presentation.controllers.JavaFxTestSupport.onJavaFxThread;
import static org.junit.jupiter.api.Assertions.*;

class ProjectScreensTest {
    private static final LocalDate START = LocalDate.of(2026, 2, 10);
    private static final Client CLIENT = new Client("27", "Client - East", "Contact", "123", "Address");
    private static final ProjectOverview ADMIN_PROJECT = new ProjectOverview(9, "Admin project", START,
            START.plusDays(3), 4);
    private static final ProjectOverview EMPLOYEE_PROJECT = new ProjectOverview(12, "Assigned project", START,
            START, 1);
    private static final ClientRepository CLIENTS = new ClientRepository() {
        @Override public List<Client> findAll() { return List.of(CLIENT); }
        @Override public void add(Client client) { throw new UnsupportedOperationException(); }
        @Override public int suggestNextId() { throw new UnsupportedOperationException(); }
    };

    @Test
    void administratorAndEmployeeUseDifferentSummaryQueries() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeProjectRepository();
            FXMLLoader loader = load("projectsummary");
            ProjectSummaryController summary = loader.getController();
            summary.setRepositories(repository, CLIENTS, TaskScreensTest.TASKS, TaskScreensTest.EMPLOYEES);
            summary.setFacade(new ProjectManagementFacade(repository, TaskScreensTest.EMPLOYEES, CLIENTS, TaskScreensTest.TASKS));
            Accordion accordion = (Accordion) loader.getNamespace().get("accordion");
            ButtonBase create = (ButtonBase) loader.getNamespace().get("btnProjectDetail");

            summary.setUserRole("ADMIN_AUTH");
            summary.initializeProjects(summary.getUserRole());
            assertEquals(List.of("Admin project", "Assigned project"), projectNames(accordion));
            assertFalse(create.isDisabled());
            assertEquals(1, repository.adminSummaryReads);
            assertTrue(repository.employeeSummaryIds.isEmpty());

            summary.setEmployeeId(41);
            summary.setUserRole("EMPLOYEE_AUTH");
            summary.initializeProjects(summary.getUserRole());
            assertEquals(List.of("Assigned project"), projectNames(accordion));
            assertTrue(create.isDisabled());
            assertEquals(1, repository.adminSummaryReads);
            assertEquals(List.of(41), repository.employeeSummaryIds);
        });
    }

    @Test
    void employeeDashboardUsesAssignedQueryAndPreservesEmployeeIdWhenOpeningSummary() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeProjectRepository();
            FXMLLoader loader = new FXMLLoader(getClass().getResource("../views/intropageemployee.fxml"));
            loader.setControllerFactory(type -> new IntroPageEmployee(repository, CLIENTS, TaskScreensTest.TASKS, TaskScreensTest.EMPLOYEES));
            Parent root = loader.load();
            IntroPageEmployee dashboard = loader.getController();
            dashboard.setEmployeeId(41);
            dashboard.setUserRole("EMPLOYEE_AUTH");
            dashboard.getProjectTableData();
            assertEquals(List.of(41), repository.employeeDashboardIds);
            assertEquals("Assigned project", dashboard.projectTableView.getItems().get(0).getProjectName());
            assertEquals("Vous avez 1 projets en cours", dashboard.projectCountLabel.getText());

            Stage stage = new Stage();
            try {
                stage.setScene(new Scene(root));
                dashboard.allProjectsBtn.fire();
                assertEquals(List.of(41), repository.employeeSummaryIds);
                assertEquals(0, repository.adminSummaryReads);
                assertEquals(List.of("Assigned project"),
                        projectNames((Accordion) stage.getScene().getRoot().lookup("#accordion")));
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void summaryAndNewProjectRoundTripKeepsInjectedRepositories() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeProjectRepository();
            FXMLLoader loader = load("projectsummary");
            ProjectSummaryController summary = loader.getController();
            summary.setRepositories(repository, CLIENTS, TaskScreensTest.TASKS, TaskScreensTest.EMPLOYEES);
            summary.setFacade(new ProjectManagementFacade(repository, TaskScreensTest.EMPLOYEES, CLIENTS, TaskScreensTest.TASKS));
            summary.setAdminId(51);
            summary.setUserRole("ADMIN_AUTH");
            summary.initializeProjects(summary.getUserRole());

            Stage stage = new Stage();
            try {
                stage.setScene(new Scene(loader.getRoot()));
                ((ButtonBase) loader.getNamespace().get("btnProjectDetail")).fire();
                Parent details = stage.getScene().getRoot();
                var id = (javafx.scene.control.TextField) details.lookup("#ProjectID");
                assertEquals("73", id.getText());
                var clients = (javafx.scene.control.ChoiceBox<?>) details.lookup("#projectClient");
                assertEquals(List.of(CLIENT), clients.getItems());
                ((ButtonBase) details.lookup("#allproject")).fire();
                assertEquals(2, repository.adminSummaryReads);
                assertEquals(List.of("Admin project", "Assigned project"),
                        projectNames((Accordion) stage.getScene().getRoot().lookup("#accordion")));
                ((ButtonBase) stage.getScene().getRoot().lookup("#allproject")).fire();
                assertEquals(3, repository.adminSummaryReads);
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void createsSameDayProjectWithTypedValuesAndIgnoresRepeatedDateEvents() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeProjectRepository();
            ProjectDetailController form = newProject(repository);
            form.getProjectName().setText("New project");
            form.projectClient.setValue(CLIENT);
            form.getStart_date().setValue(START);
            form.getEnd_date().setValue(START);
            fireDateEvent(form);
            fireDateEvent(form);

            assertEquals(List.of(new NewProject(73, "New project", START, START, 1, 27)), repository.inserted);
            assertEquals(1, repository.insertAttempts);
            assertTrue(form.getProjectName().isDisabled());
            assertTrue(form.getEnd_date().isDisabled());
        });
    }

    @Test
    void createsAfterDatesWhenClientIsSelectedLast() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeProjectRepository();
            ProjectDetailController form = newProject(repository);
            form.getStart_date().setValue(START);
            form.getEnd_date().setValue(START.plusDays(2));
            form.getProjectName().setText("Client last");
            assertEquals(0, repository.insertAttempts);
            form.projectClient.setValue(CLIENT);
            assertEquals(List.of(new NewProject(73, "Client last", START, START.plusDays(2), 3, 27)),
                    repository.inserted);
        });
    }

    @Test
    void createsAfterDatesWhenNameIsCommittedLast() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeProjectRepository();
            ProjectDetailController form = newProject(repository);
            form.getStart_date().setValue(START);
            form.getEnd_date().setValue(START);
            form.projectClient.setValue(CLIENT);
            form.getProjectName().setText("N");
            assertEquals(0, repository.insertAttempts);
            form.getProjectName().setText("Name last");
            form.getProjectName().fireEvent(new ActionEvent(form.getProjectName(), form.getProjectName()));
            assertEquals(List.of(new NewProject(73, "Name last", START, START, 1, 27)), repository.inserted);
            fireDateEvent(form);
            assertEquals(1, repository.insertAttempts);
        });
    }

    @Test
    void leavingPartiallyEnteredNameDoesNotSaveProject() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeProjectRepository();
            FXMLLoader loader = load("projectdetail");
            ProjectDetailController form = loader.getController();
            form.setRepositories(repository, CLIENTS, TaskScreensTest.TASKS, TaskScreensTest.EMPLOYEES);
            form.setFacade(new ProjectManagementFacade(repository, TaskScreensTest.EMPLOYEES, CLIENTS, TaskScreensTest.TASKS));
            form.setUserRole("ADMIN_AUTH");
            form.openNewProject();
            form.getStart_date().setValue(START);
            form.getEnd_date().setValue(START);
            form.projectClient.setValue(CLIENT);

            Stage stage = new Stage();
            try {
                stage.setScene(new Scene(loader.getRoot()));
                stage.show();
                form.getProjectName().requestFocus();
                assertSame(form.getProjectName(), stage.getScene().getFocusOwner());
                form.getProjectName().setText("Partially typed");
                form.homeBackBtn.requestFocus();
                assertSame(form.homeBackBtn, stage.getScene().getFocusOwner());
                assertEquals(0, repository.insertAttempts);
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void detailHomeReturnsToAdminDashboardWithInjectedRepositoriesAndAdminId() throws Exception {
        onJavaFxThread(() -> verifyDetailHome("ADMIN_AUTH", 51));
    }

    @Test
    void detailHomeReturnsToEmployeeDashboardWithInjectedRepositoryAndEmployeeId() throws Exception {
        onJavaFxThread(() -> verifyDetailHome("EMPLOYEE_AUTH", 41));
    }

    private void verifyDetailHome(String role, int userId) throws IOException {
        var repository = new FakeProjectRepository();
        FXMLLoader loader = new FXMLLoader(getClass().getResource("../views/projectdetail.fxml"));
        var returnedLoader = new java.util.concurrent.atomic.AtomicReference<FXMLLoader>();
        loader.setControllerFactory(type -> new ProjectDetailController() {
            @Override
            FXMLLoader dashboardLoader(boolean admin) {
                FXMLLoader dashboard = super.dashboardLoader(admin);
                returnedLoader.set(dashboard);
                return dashboard;
            }
        });
        Parent root = loader.load();
        ProjectDetailController detail = loader.getController();
        detail.setRepositories(repository, CLIENTS, TaskScreensTest.TASKS, TaskScreensTest.EMPLOYEES);
        detail.setFacade(new ProjectManagementFacade(repository, TaskScreensTest.EMPLOYEES, CLIENTS, TaskScreensTest.TASKS));
        detail.setUserRole(role);
        detail.setAdminId("ADMIN_AUTH".equals(role) ? userId : 0);
        detail.setEmployeeId("EMPLOYEE_AUTH".equals(role) ? userId : 0);

        Stage stage = new Stage();
        try {
            stage.setScene(new Scene(root));
            detail.homeBackBtn.fire();
            FXMLLoader dashboard = returnedLoader.get();
            assertNotNull(dashboard);
            assertSame(dashboard.getRoot(), stage.getScene().getRoot());
            if ("ADMIN_AUTH".equals(role)) {
                IntroPageAdmin admin = assertInstanceOf(IntroPageAdmin.class, dashboard.getController());
                assertEquals(role, admin.getUserRole());
                assertEquals(userId, admin.getAdminId());
                assertEquals(1, repository.adminDashboardReads);
                assertEquals("Admin project", admin.projectTableView.getItems().get(0).getProjectName());
                admin.addNewProjectBtn.fire();
                var choices = (javafx.scene.control.ChoiceBox<?>) stage.getScene().getRoot().lookup("#projectClient");
                assertEquals(List.of(CLIENT), choices.getItems());
                assertEquals(1, repository.previewReads);
            } else {
                IntroPageEmployee employee = assertInstanceOf(IntroPageEmployee.class, dashboard.getController());
                assertEquals(role, employee.getUserRole());
                assertEquals(userId, employee.getEmployeeId());
                assertEquals(List.of(userId), repository.employeeDashboardIds);
                assertEquals("Assigned project", employee.projectTableView.getItems().get(0).getProjectName());
                employee.allProjectsBtn.fire();
                assertEquals(List.of(userId), repository.employeeSummaryIds);
            }
        } finally {
            stage.close();
        }
    }

    @Test
    void validatesDatesNameAndClientBeforeCreatingProject() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeProjectRepository();
            ProjectDetailController form = newProject(repository);
            form.getEnd_date().setValue(START);
            fireDateEvent(form);
            assertTrue(form.invalid_date_label.isVisible());
            assertTrue(form.invalid_date_label.getText().contains("début"));
            form.getStart_date().setValue(START);
            form.getEnd_date().setValue(START.minusDays(1));
            fireDateEvent(form);
            assertTrue(form.invalid_date_label.getText().contains("fin"));
            form.getEnd_date().setValue(START.plusDays(2));
            fireDateEvent(form);
            assertEquals("Saisissez le nom du projet.", form.invalid_date_label.getText());
            form.getProjectName().setText("New project");
            fireDateEvent(form);
            assertEquals("Sélectionnez un client.", form.invalid_date_label.getText());
            assertEquals(0, repository.insertAttempts);
            assertFalse(form.getProjectName().isDisabled());
        });
    }

    @Test
    void failedInsertLeavesFormEditableForRetry() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeProjectRepository();
            repository.failInsert = true;
            ProjectDetailController form = newProject(repository);
            form.getProjectName().setText("Retry project");
            form.projectClient.setValue(CLIENT);
            form.getStart_date().setValue(START);
            form.getEnd_date().setValue(START.plusDays(2));
            if (repository.insertAttempts == 0) {
                fireDateEvent(form);
            }
            assertEquals(1, repository.insertAttempts);
            assertTrue(repository.inserted.isEmpty());
            assertEquals("Impossible d'ajouter le projet.", form.invalid_date_label.getText());
            assertFalse(form.getProjectName().isDisabled());
            assertFalse(form.getEnd_date().isDisabled());

            repository.failInsert = false;
            fireDateEvent(form);
            assertEquals(List.of(new NewProject(73, "Retry project", START, START.plusDays(2), 3, 27)),
                    repository.inserted);
            assertEquals(2, repository.insertAttempts);
        });
    }

    @Test
    void openingExistingEmployeeProjectDoesNotPreviewOrInsert() throws Exception {
        onJavaFxThread(() -> {
            var repository = new FakeProjectRepository();
            ProjectDetailController form = load("projectdetail").getController();
            form.setRepositories(repository, CLIENTS, TaskScreensTest.TASKS, TaskScreensTest.EMPLOYEES);
            form.setFacade(new ProjectManagementFacade(repository, TaskScreensTest.EMPLOYEES, CLIENTS, TaskScreensTest.TASKS));
            form.setUserRole("EMPLOYEE_AUTH");
            form.setEmployeeId(41);
            form.showExistingProject(new ProjectSummary(EMPLOYEE_PROJECT, 27, "Client - East"));
            fireDateEvent(form);

            assertEquals("12", form.getProjectID().getText());
            assertEquals("Client - East", form.ClientNameText.getText());
            assertEquals(START, form.getStart_date().getValue());
            assertEquals(" 1 jours", form.getEsti_time().getText());
            assertFalse(form.tableview.isEditable());
            assertTrue(form.btnProjectDetail.isDisabled());
            assertEquals(0, repository.previewReads);
            assertEquals(0, repository.insertAttempts);
        });
    }

    @Test
    void aggregateRejectionAndValidationFailureKeepProjectEditableAndAllowRetry() throws Exception {
        onJavaFxThread(() -> {
            for (var rejection : ProjectRepository.CreationResult.values()) {
                if (rejection == ProjectRepository.CreationResult.CREATED) continue;
                var repository = new FakeProjectRepository();
                repository.rejection = rejection;
                var form = newProject(repository);
                form.getProjectName().setText("Retry");
                form.projectClient.setValue(CLIENT);
                form.getStart_date().setValue(START);
                form.getEnd_date().setValue(START);
                fireDateEvent(form);
                assertTrue(repository.inserted.isEmpty());
                assertFalse(form.getProjectName().isDisabled());
                assertFalse(form.getProjectID().isDisabled());
                assertFalse(form.getEnd_date().isDisabled());
                assertEquals("Impossible d'ajouter le projet.", form.invalid_date_label.getText());
                repository.rejection = ProjectRepository.CreationResult.CREATED;
                repository.invalidInsert = true;
                fireDateEvent(form);
                assertTrue(repository.inserted.isEmpty());
                assertFalse(form.getProjectName().isDisabled());
                repository.invalidInsert = false;
                fireDateEvent(form);
                fireDateEvent(form);
                assertEquals(List.of(new NewProject(73, "Retry", START, START, 1, 27)), repository.inserted);
                assertEquals(1, repository.insertAttempts);
                assertTrue(form.getProjectName().isDisabled());
            }
        });
    }

    private static ProjectDetailController newProject(FakeProjectRepository repository) throws IOException {
        ProjectDetailController form = load("projectdetail").getController();
        form.setRepositories(repository, CLIENTS, TaskScreensTest.TASKS, TaskScreensTest.EMPLOYEES);
        form.setFacade(new ProjectManagementFacade(repository, TaskScreensTest.EMPLOYEES, CLIENTS, TaskScreensTest.TASKS));
        form.setUserRole("ADMIN_AUTH");
        form.openNewProject();
        return form;
    }

    private static void fireDateEvent(ProjectDetailController form) {
        form.getEnd_date().fireEvent(new ActionEvent(form.getEnd_date(), form.getEnd_date()));
    }

    private static FXMLLoader load(String name) throws IOException {
        FXMLLoader loader = new FXMLLoader(ProjectScreensTest.class.getResource("../views/" + name + ".fxml"));
        loader.load();
        return loader;
    }

    private static List<String> projectNames(Accordion accordion) {
        return accordion.getPanes().stream().map(TitledPane::getText).toList();
    }

    private static final class FakeProjectRepository implements ProjectRepository {
        private final List<Integer> employeeDashboardIds = new ArrayList<>();
        private final List<Integer> employeeSummaryIds = new ArrayList<>();
        private final List<NewProject> inserted = new ArrayList<>();
        private int adminSummaryReads;
        private int adminDashboardReads;
        private int previewReads;
        private int insertAttempts;
        private boolean failInsert;
        private boolean invalidInsert;
        private CreationResult rejection = CreationResult.CREATED;

        @Override
        public List<ProjectOverview> findActiveForAdmin() {
            adminDashboardReads++;
            return List.of(ADMIN_PROJECT);
        }

        @Override
        public List<ProjectOverview> findAssignedForEmployee(int employeeId) {
            employeeDashboardIds.add(employeeId);
            return employeeId == 41 ? List.of(EMPLOYEE_PROJECT) : List.of();
        }

        @Override
        public List<ProjectSummary> findAllSummariesForAdmin() {
            adminSummaryReads++;
            return List.of(new ProjectSummary(ADMIN_PROJECT, 27, "Client - East"),
                    new ProjectSummary(EMPLOYEE_PROJECT, 27, "Client - East"));
        }

        @Override
        public List<ProjectSummary> findSummariesForEmployee(int employeeId) {
            employeeSummaryIds.add(employeeId);
            return employeeId == 41 ? List.of(new ProjectSummary(EMPLOYEE_PROJECT, 27, "Client - East")) : List.of();
        }

        @Override public Optional<ProjectDates> findDatesById(int projectId) { return Optional.empty(); }

        @Override
        public int suggestNextId() {
            previewReads++;
            return 73;
        }

        @Override
        public CreationResult addWithTasks(NewProject project, List<TaskRepository.NewTask> tasks) {
            assertTrue(tasks.isEmpty());
            if (rejection != CreationResult.CREATED) {
                return rejection;
            }
            if (invalidInsert) {
                throw new IllegalArgumentException("Invalid request");
            }
            add(project);
            return CreationResult.CREATED;
        }

        @Override
        public void add(NewProject project) {
            insertAttempts++;
            if (failInsert) {
                throw new IllegalStateException("Simulated insert failure");
            }
            inserted.add(project);
        }
    }
}
