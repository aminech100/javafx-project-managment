package App.presentation.controllers;

import App.dao.entities.Client;
import App.dao.entities.Task;
import App.dao.repositories.ClientRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import App.patterns.observer.ProjectSubject;
import App.services.ProjectManagementFacade;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static App.presentation.controllers.JavaFxTestSupport.onJavaFxThread;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Focused UI tests for AM-2: Observer-driven TableView refresh, project scoping,
 * JavaFX Application Thread dispatch, and view lifecycle cleanup.
 */
class ProjectDetailObserverUiTest {

    private static final LocalDate DATE = LocalDate.of(2026, 3, 1);

    // Refresh the task table when an event targets the currently open project
    @Test
    @DisplayName("Observer refreshes TableView on TASK_ADDED and TASK_ASSIGNED for current project")
    void observerRefreshesTableForMatchingProject() throws Exception {
        onJavaFxThread(() -> {
            try (UiFixture fixture = new UiFixture(11)) {
                assertEquals(1, fixture.detail.tableview.getItems().size());
                int loadsBefore = fixture.repository.findCalls.get();

                fixture.repository.tasks.add(new Task.Builder("New Task").taskTime("4").taskProgress("20%").build());
                TaskRepository.NewTask added = new TaskRepository.NewTask(11, "New Task", DATE, DATE, 4, "#112233", "None", 1);
                ProjectSubject.getInstance().notifyObservers("TASK_ADDED", added);

                assertEquals(loadsBefore + 1, fixture.repository.findCalls.get());
                assertEquals(2, fixture.detail.tableview.getItems().size());

                TaskRepository.TaskAssignment assigned = new TaskRepository.TaskAssignment(11, "New Task", 2);
                ProjectSubject.getInstance().notifyObservers("TASK_ASSIGNED", assigned);

                assertEquals(loadsBefore + 2, fixture.repository.findCalls.get());
            }
        });
    }

    // Ignore events belonging to a different project so unrelated views do not reload
    @Test
    @DisplayName("Observer ignores TASK_ADDED and TASK_ASSIGNED events for other projects")
    void observerIgnoresEventsForOtherProjects() throws Exception {
        onJavaFxThread(() -> {
            try (UiFixture fixture = new UiFixture(11)) {
                int loadsBefore = fixture.repository.findCalls.get();

                TaskRepository.NewTask otherAdded = new TaskRepository.NewTask(99, "Other", DATE, DATE, 2, "#000000", "None", 1);
                TaskRepository.TaskAssignment otherAssigned = new TaskRepository.TaskAssignment(99, "Other", 1);

                ProjectSubject.getInstance().notifyObservers("TASK_ADDED", otherAdded);
                ProjectSubject.getInstance().notifyObservers("TASK_ASSIGNED", otherAssigned);

                assertEquals(loadsBefore, fixture.repository.findCalls.get());
                assertEquals(1, fixture.detail.tableview.getItems().size());
            }
        });
    }

    // Notifications published from a background thread must safely update the TableView on the FX thread
    @Test
    @DisplayName("Observer dispatches background-thread notifications onto the JavaFX Application Thread")
    void observerDispatchesBackgroundEventOntoFxThread() throws Exception {
        UiFixture[] holder = new UiFixture[1];
        onJavaFxThread(() -> holder[0] = new UiFixture(11));

        try {
            UiFixture fixture = holder[0];
            fixture.repository.tasks.add(new Task.Builder("Async Task").taskTime("3").taskProgress("10%").build());
            CountDownLatch published = new CountDownLatch(1);
            Thread worker = new Thread(() -> {
                TaskRepository.NewTask added = new TaskRepository.NewTask(11, "Async Task", DATE, DATE, 3, "#334455", "None", 1);
                ProjectSubject.getInstance().notifyObservers("TASK_ADDED", added);
                published.countDown();
            });
            worker.start();
            assertTrue(published.await(5, TimeUnit.SECONDS));

            // Flush the JavaFX event queue and verify the TableView updated cleanly
            onJavaFxThread(() -> assertEquals(2, fixture.detail.tableview.getItems().size()));
        } finally {
            onJavaFxThread(() -> holder[0].close());
        }
    }

    // Disposing or hiding the view detaches the controller so later events do not hit a dead screen
    @Test
    @DisplayName("Lifecycle cleanup: hiding the window or calling dispose() detaches the controller")
    void observerDetachesWhenWindowClosesOrDisposes() throws Exception {
        onJavaFxThread(() -> {
            try (UiFixture fixture = new UiFixture(11)) {
                Stage stage = new Stage();
                stage.setScene(new Scene(fixture.root));
                stage.show();
                int loadsBefore = fixture.repository.findCalls.get();

                stage.hide();

                TaskRepository.NewTask added = new TaskRepository.NewTask(11, "Late Task", DATE, DATE, 1, "#000000", "None", 1);
                ProjectSubject.getInstance().notifyObservers("TASK_ADDED", added);

                assertEquals(loadsBefore, fixture.repository.findCalls.get());
            }
        });
    }

    private static final class UiFixture implements AutoCloseable {
        final StubTaskRepository repository = new StubTaskRepository();
        final Parent root;
        final ProjectDetailController detail;

        UiFixture(int projectId) throws Exception {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("../views/projectdetail.fxml"));
            root = loader.load();
            detail = loader.getController();
            ProjectRepository projects = stubProjectRepository();
            ClientRepository clients = stubClientRepository();
            detail.setRepositories(projects, clients, repository, TaskScreensTest.EMPLOYEES);
            detail.setFacade(new ProjectManagementFacade(projects, TaskScreensTest.EMPLOYEES, clients, repository));
            detail.setUserRole("ADMIN_AUTH");
            detail.showExistingProject(new ProjectRepository.ProjectSummary(
                    new ProjectRepository.ProjectOverview(projectId, "Project " + projectId, DATE, DATE, 1), 1, "Client"));
            detail.getTableData();
        }

        private static ProjectRepository stubProjectRepository() {
            return new ProjectRepository() {
                @Override public List<ProjectOverview> findActiveForAdmin() { return List.of(); }
                @Override public List<ProjectOverview> findAssignedForEmployee(int id) { return List.of(); }
                @Override public List<ProjectSummary> findAllSummariesForAdmin() { return List.of(); }
                @Override public List<ProjectSummary> findSummariesForEmployee(int id) { return List.of(); }
                @Override public java.util.Optional<ProjectDates> findDatesById(int id) { return java.util.Optional.empty(); }
                @Override public int suggestNextId() { return 1; }
                @Override public CreationResult addWithTasks(NewProject project, List<TaskRepository.NewTask> tasks) {
                    throw new UnsupportedOperationException();
                }
                @Override public void add(NewProject project) { throw new UnsupportedOperationException(); }
            };
        }

        private static ClientRepository stubClientRepository() {
            return new ClientRepository() {
                @Override public List<Client> findAll() { return List.of(); }
                @Override public int suggestNextId() { return 1; }
                @Override public void add(Client client) { throw new UnsupportedOperationException(); }
            };
        }

        @Override
        public void close() {
            detail.dispose();
        }
    }

    private static final class StubTaskRepository implements TaskRepository {
        final List<Task> tasks = new ArrayList<>(List.of(
                new Task.Builder("Initial").taskTime("2").taskProgress("0%").build()));
        final AtomicInteger findCalls = new AtomicInteger();

        @Override
        public List<Task> findByProjectId(int projectId) {
            findCalls.incrementAndGet();
            return new ArrayList<>(tasks);
        }

        @Override public List<String> findDependencyNamesByProjectId(int projectId) { return List.of(); }
        @Override public List<GanttTask> findGanttTasksByProjectId(int projectId) { return List.of(); }
        @Override public CreateResult add(NewTask task) { return CreateResult.CREATED; }
        @Override public MutationResult updateProgress(int projectId, String taskName, String progress) { return MutationResult.APPLIED; }
        @Override public MutationResult delete(int projectId, String taskName) { return MutationResult.APPLIED; }
        @Override public AssignmentResult assignEmployee(int projectId, String taskName, int employeeId) { return AssignmentResult.ASSIGNED; }
    }
}
