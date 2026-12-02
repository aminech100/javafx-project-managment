package App.presentation.controllers;

import App.services.ProjectManagementFacade;

import App.dao.entities.Task;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import App.patterns.observer.Observer;
import App.patterns.observer.ProjectSubject;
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
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static App.presentation.controllers.JavaFxTestSupport.onJavaFxThread;
import static org.junit.jupiter.api.Assertions.*;

class TaskObserverIntegrationTest {
    private static final LocalDate DATE = LocalDate.of(2026, 2, 10);

    @Test
    void updatesAndDeletesPublishAfterPersistenceAndStayWithinPersistedProject() throws Exception {
        onJavaFxThread(() -> {
            try (DetailFixture fixture = new DetailFixture()) {
                List<String> events = new ArrayList<>();
                fixture.observe((kind, payload) -> {
                    events.add(kind);
                    assertEquals("Shared", ((Task) payload).getTaskName());
                    assertEquals("0%", fixture.repository.progress.get(12));
                    if ("TASK_UPDATED".equals(kind)) {
                        assertEquals("75%", fixture.repository.progress.get(11));
                        assertEquals("75%", fixture.detail.tableview.getItems().get(0).getTaskProgress());
                    } else {
                        assertFalse(fixture.repository.progress.containsKey(11));
                        assertTrue(fixture.detail.tableview.getItems().isEmpty());
                    }
                });
                fixture.detail.getProjectID().setText("12");
                fixture.edit();
                fixture.delete();
                assertEquals(List.of("TASK_UPDATED", "TASK_DELETED"), events);
                assertEquals(List.of("11:Shared", "11:Shared"), fixture.repository.mutations);
                assertEquals("0%", fixture.repository.progress.get(12));
            }
        });
    }

    @Test
    void missingMutationsPublishNothing() throws Exception {
        verifyRejected(TaskRepository.MutationResult.NOT_FOUND, false);
    }

    @Test
    void ambiguousMutationsPublishNothing() throws Exception {
        verifyRejected(TaskRepository.MutationResult.AMBIGUOUS, false);
    }

    @Test
    void repositoryFailuresPublishNothing() throws Exception {
        verifyRejected(TaskRepository.MutationResult.APPLIED, true);
    }

    @Test
    void employeeMutationsPublishNothing() throws Exception {
        onJavaFxThread(() -> {
            try (DetailFixture fixture = new DetailFixture()) {
                fixture.detail.setUserRole("EMPLOYEE_AUTH");
                List<String> events = new ArrayList<>();
                fixture.observe((kind, payload) -> events.add(kind));
                fixture.edit();
                fixture.delete();
                assertTrue(events.isEmpty());
                assertTrue(fixture.repository.mutations.isEmpty());
                assertEquals("0%", fixture.repository.progress.get(11));
            }
        });
    }

    @Test
    void updateNotificationFailureKeepsCommittedProgressAndSuccessState() throws Exception {
        onJavaFxThread(() -> {
            try (DetailFixture fixture = new DetailFixture()) {
                fixture.observe((kind, payload) -> { throw new IllegalStateException("Subscriber failure"); });
                assertDoesNotThrow(fixture::edit);
                assertEquals("75%", fixture.repository.progress.get(11));
                assertEquals("75%", fixture.detail.tableview.getItems().get(0).getTaskProgress());
                assertFalse(fixture.detail.invalid_date_label.isVisible());
                assertEquals(1, fixture.repository.mutations.size());
            }
        });
    }

    @Test
    void deleteNotificationFailureKeepsCommittedDeletionAndSuccessState() throws Exception {
        onJavaFxThread(() -> {
            try (DetailFixture fixture = new DetailFixture()) {
                fixture.observe((kind, payload) -> { throw new IllegalArgumentException("Subscriber failure"); });
                assertDoesNotThrow(fixture::delete);
                assertFalse(fixture.repository.progress.containsKey(11));
                assertEquals("0%", fixture.repository.progress.get(12));
                assertTrue(fixture.detail.tableview.getItems().isEmpty());
                assertFalse(fixture.detail.invalid_date_label.isVisible());
                assertEquals(1, fixture.repository.mutations.size());
            }
        });
    }

    @Test
    void creationPublishesOnceAfterPersistenceWithCreationRequestPayload() throws Exception {
        onJavaFxThread(() -> {
            try (AddFixture fixture = new AddFixture()) {
                List<Object> payloads = new ArrayList<>();
                fixture.observer = (kind, payload) -> {
                    assertEquals("TASK_ADDED", kind);
                    assertTrue(fixture.form.wasCreated());
                    assertEquals(List.of(payload), fixture.repository.created);
                    payloads.add(payload);
                };
                ProjectSubject.getInstance().attach(fixture.observer);
                fixture.submit.fire();
                fixture.submit.fire();
                assertEquals(1, payloads.size());
                TaskRepository.NewTask task = assertInstanceOf(TaskRepository.NewTask.class, payloads.get(0));
                assertEquals(11, task.projectId());
                assertFalse(fixture.stage.isShowing());
            }
        });
    }

    @Test
    void invalidDuplicateAndFailedCreationPublishNothing() throws Exception {
        onJavaFxThread(() -> {
            try (AddFixture fixture = new AddFixture()) {
                List<String> events = new ArrayList<>();
                fixture.observer = (kind, payload) -> events.add(kind);
                ProjectSubject.getInstance().attach(fixture.observer);
                TextField name = (TextField) fixture.loader.getNamespace().get("Task_name");
                name.clear();
                fixture.submit.fire();
                name.setText("Shared");
                fixture.repository.createResult = TaskRepository.CreateResult.DUPLICATE_NAME;
                fixture.submit.fire();
                fixture.repository.fail = true;
                fixture.submit.fire();
                assertTrue(events.isEmpty());
                assertTrue(fixture.repository.created.isEmpty());
                assertFalse(fixture.form.wasCreated());
                assertTrue(fixture.stage.isShowing());
            }
        });
    }

    @Test
    void creationNotificationFailureStillClosesSuccessfulForm() throws Exception {
        onJavaFxThread(() -> {
            try (AddFixture fixture = new AddFixture()) {
                fixture.observer = (kind, payload) -> { throw new UnsupportedOperationException("Subscriber failure"); };
                ProjectSubject.getInstance().attach(fixture.observer);
                assertDoesNotThrow(fixture.submit::fire);
                assertTrue(fixture.form.wasCreated());
                assertFalse(fixture.stage.isShowing());
                assertFalse(((Label) fixture.loader.getNamespace().get("invalid_date_label")).getText()
                        .contains("Impossible"));
                assertEquals(1, fixture.repository.created.size());
            }
        });
    }

    private void verifyRejected(TaskRepository.MutationResult result, boolean fail) throws Exception {
        onJavaFxThread(() -> {
            try (DetailFixture fixture = new DetailFixture()) {
                fixture.repository.result = result;
                fixture.repository.fail = fail;
                List<String> events = new ArrayList<>();
                fixture.observe((kind, payload) -> events.add(kind));
                fixture.edit();
                fixture.delete();
                assertTrue(events.isEmpty());
                assertEquals("0%", fixture.repository.progress.get(11));
                assertEquals("0%", fixture.detail.tableview.getItems().get(0).getTaskProgress());
                assertEquals(1, fixture.detail.tableview.getItems().size());
                assertTrue(fixture.detail.invalid_date_label.isVisible());
                assertEquals(2, fixture.repository.mutations.size());
            }
        });
    }

    private static final class DetailFixture implements AutoCloseable {
        final RecordingTaskRepository repository = new RecordingTaskRepository();
        final ProjectDetailController detail;
        Observer observer;

        DetailFixture() throws Exception {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("../views/projectdetail.fxml"));
            loader.load();
            detail = loader.getController();
            var projects = nullProjectRepository();
            var clients = nullClientRepository();
            detail.setRepositories(projects, clients, repository, TaskScreensTest.EMPLOYEES);
            detail.setFacade(new ProjectManagementFacade(projects, TaskScreensTest.EMPLOYEES, clients, repository));
            detail.setUserRole("ADMIN_AUTH");
            detail.showExistingProject(new ProjectRepository.ProjectSummary(
                    new ProjectRepository.ProjectOverview(11, "Project", DATE, DATE, 1), 1, "Client"));
            detail.getTableData();
        }

        void observe(Observer observer) {
            this.observer = observer;
            ProjectSubject.getInstance().attach(observer);
        }

        void edit() {
            detail.onEditProgress(new TableColumn.CellEditEvent<>(detail.tableview,
                    new TablePosition<>(detail.tableview, 0, detail.TaskProgress),
                    TableColumn.editCommitEvent(), "75%"));
        }

        void delete() {
            detail.tableview.getSelectionModel().selectFirst();
            detail.DeleteTaskHandle(new ActionEvent(detail.DeleteTaskButton, detail.DeleteTaskButton));
        }

        @Override public void close() {
            ProjectSubject.getInstance().detach(observer);
            ProjectSubject.getInstance().detach(detail);
        }
    }

    private static final class AddFixture implements AutoCloseable {
        final RecordingTaskRepository repository = new RecordingTaskRepository();
        final FXMLLoader loader = new FXMLLoader(getClass().getResource("../views/addtask.fxml"));
        final AddtaskController form;
        final Stage stage = new Stage();
        final ButtonBase submit;
        Observer observer;

        AddFixture() throws Exception {
            loader.load();
            form = loader.getController();
            form.openProject(11, "Project",
                    new ProjectManagementFacade(nullProjectRepository(), TaskScreensTest.EMPLOYEES,
                            nullClientRepository(), repository), repository);
            var fields = loader.getNamespace();
            ((TextField) fields.get("Task_name")).setText("Shared");
            ((DatePicker) fields.get("task_start_date")).setValue(DATE);
            ((DatePicker) fields.get("task_end_date")).setValue(DATE);
            ((ChoiceBox<?>) fields.get("employeeAssigned")).getSelectionModel().selectFirst();
            ((ColorPicker) fields.get("task_color")).setValue(Color.BLUE);
            submit = (ButtonBase) fields.get("AddTaskButton");
            stage.setScene(new Scene(loader.getRoot()));
            stage.show();
        }

        @Override public void close() {
            ProjectSubject.getInstance().detach(observer);
            stage.close();
        }
    }

    private static final class RecordingTaskRepository implements TaskRepository {
        final Map<Integer, String> progress = new HashMap<>(Map.of(11, "0%", 12, "0%"));
        final List<String> mutations = new ArrayList<>();
        final List<NewTask> created = new ArrayList<>();
        MutationResult result = MutationResult.APPLIED;
        CreateResult createResult = CreateResult.CREATED;
        boolean fail;

        @Override public List<Task> findByProjectId(int id) {
            return List.of(new Task.Builder("Shared").taskProgress(progress.get(id)).build());
        }
        @Override public List<String> findDependencyNamesByProjectId(int id) { return List.of(); }
        @Override public List<GanttTask> findGanttTasksByProjectId(int id) { return List.of(); }

        @Override public AssignmentResult assignEmployee(int projectId, String taskName, int employeeId) {
            throw new AssertionError("Unexpected assignment");
        }
        @Override public CreateResult add(NewTask task) {
            if (fail) { throw new IllegalStateException("Repository failure"); }
            if (createResult == CreateResult.CREATED) { created.add(task); }
            return createResult;
        }

        @Override public MutationResult updateProgress(int id, String name, String value) {
            MutationResult outcome = mutation(id, name);
            if (outcome == MutationResult.APPLIED) { progress.put(id, value); }
            return outcome;
        }

        @Override public MutationResult delete(int id, String name) {
            MutationResult outcome = mutation(id, name);
            if (outcome == MutationResult.APPLIED) { progress.remove(id); }
            return outcome;
        }

        private MutationResult mutation(int id, String name) {
            mutations.add(id + ":" + name);
            if (fail) { throw new IllegalStateException("Repository failure"); }
            return result;
        }
    }

    private static ProjectRepository nullProjectRepository() {
        return new ProjectRepository() {
            @Override public List<ProjectOverview> findActiveForAdmin() { return List.of(); }
            @Override public List<ProjectOverview> findAssignedForEmployee(int id) { return List.of(); }
            @Override public List<ProjectSummary> findAllSummariesForAdmin() { return List.of(); }
            @Override public List<ProjectSummary> findSummariesForEmployee(int id) { return List.of(); }
            @Override public java.util.Optional<ProjectDates> findDatesById(int id) { return java.util.Optional.empty(); }
            @Override public int suggestNextId() { return 1; }
            @Override public CreationResult addWithTasks(NewProject project, List<TaskRepository.NewTask> tasks) {
                throw new AssertionError("Unexpected aggregate creation");
            }
            @Override public void add(NewProject project) { throw new UnsupportedOperationException(); }
        };
    }

    private static App.dao.repositories.ClientRepository nullClientRepository() {
        return new App.dao.repositories.ClientRepository() {
            @Override public List<App.dao.entities.Client> findAll() { return List.of(); }
            @Override public int suggestNextId() { return 1; }
            @Override public void add(App.dao.entities.Client client) { throw new UnsupportedOperationException(); }
        };
    }
}
