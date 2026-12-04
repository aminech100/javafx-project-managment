package App.services;

import App.dao.entities.Client;
import App.patterns.observer.Observer;
import App.patterns.observer.ProjectSubject;
import App.dao.entities.Employee;
import App.dao.repositories.ClientRepository;
import App.dao.repositories.EmployeeRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.NullSource;
import App.dao.repositories.ProjectRepository.ProjectOverview;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class ProjectManagementFacadeTest {
    private static final LocalDate DATE = LocalDate.of(2026, 12, 1);

    @Test
    void loadsDashboardThroughTheThreeRepositoryInterfaces() {
        var fixture = new Fixture();

        var overview = fixture.facade.getDashboardOverview();

        assertEquals(fixture.projects, overview.projects().orElseThrow());
        assertEquals(fixture.employees, overview.employees().orElseThrow());
        assertEquals(fixture.clients, overview.clients().orElseThrow());
        assertEquals(List.of(Section.PROJECTS, Section.EMPLOYEES, Section.CLIENTS), fixture.reads);
        assertEquals(List.of("PROJECTS", "EMPLOYEES", "CLIENTS"), fixture.workflowReads);
    }

    @Test
    void emptyResultsAreSuccessfulSections() {
        var fixture = new Fixture();
        fixture.projects = List.of();
        fixture.employees = List.of();
        fixture.clients = List.of();

        var overview = fixture.facade.getDashboardOverview();

        assertEquals(Optional.of(List.of()), overview.projects());
        assertEquals(Optional.of(List.of()), overview.employees());
        assertEquals(Optional.of(List.of()), overview.clients());
        assertEquals(List.of("PROJECTS", "EMPLOYEES", "CLIENTS"), fixture.workflowReads);
    }

    @ParameterizedTest
    @EnumSource(Section.class)
    void oneFailedSectionDoesNotPreventLoadingTheOtherSections(Section failedSection) {
        var fixture = new Fixture();
        fixture.failures.add(failedSection);

        var overview = fixture.facade.getDashboardOverview();

        assertEquals(failedSection != Section.PROJECTS, overview.projects().isPresent());
        assertEquals(failedSection != Section.EMPLOYEES, overview.employees().isPresent());
        assertEquals(failedSection != Section.CLIENTS, overview.clients().isPresent());
        overview.projects().ifPresent(rows -> assertEquals(fixture.projects, rows));
        overview.employees().ifPresent(rows -> assertEquals(fixture.employees, rows));
        overview.clients().ifPresent(rows -> assertEquals(fixture.clients, rows));
        assertEquals(List.of(Section.PROJECTS, Section.EMPLOYEES, Section.CLIENTS), fixture.reads);
        assertEquals(List.of("PROJECTS", "EMPLOYEES", "CLIENTS"), fixture.workflowReads);
    }

    @Test
    void allFailedSectionsAreReportedIndependently() {
        var fixture = new Fixture();
        fixture.failures.addAll(EnumSet.allOf(Section.class));

        var overview = fixture.facade.getDashboardOverview();

        assertTrue(overview.projects().isEmpty());
        assertTrue(overview.employees().isEmpty());
        assertTrue(overview.clients().isEmpty());
        assertEquals(3, fixture.reads.size());
        assertEquals(List.of("PROJECTS", "EMPLOYEES", "CLIENTS"), fixture.workflowReads);
    }

    @Test
    void newProjectPreparationLoadsIdBeforeClients() {
        var fixture = new Fixture();
        var options = fixture.facade.prepareNewProject();
        assertEquals(73, options.suggestedId().orElseThrow());
        assertEquals(fixture.clients, options.clients().orElseThrow());
        assertEquals(List.of("ID", "CLIENTS"), fixture.workflowReads);
    }

    @Test
    void failedIdSuggestionStopsBeforeLoadingClients() {
        var fixture = new Fixture();
        fixture.failingStep = "ID";
        var options = fixture.facade.prepareNewProject();
        assertTrue(options.suggestedId().isEmpty());
        assertTrue(options.clients().isEmpty());
        assertEquals(List.of("ID"), fixture.workflowReads);
    }

    @Test
    void failedClientLoadRetainsSuccessfulIdSuggestion() {
        var fixture = new Fixture();
        fixture.failures.add(Section.CLIENTS);
        var options = fixture.facade.prepareNewProject();
        assertEquals(73, options.suggestedId().orElseThrow());
        assertTrue(options.clients().isEmpty());
        assertEquals(List.of("ID", "CLIENTS"), fixture.workflowReads);
    }

    @Test
    void taskPreparationLoadsScopedDependenciesBeforeEmployees() {
        var fixture = new Fixture();
        var options = fixture.facade.prepareTaskForm(7);
        assertEquals(List.of("Dependency"), options.dependencies().orElseThrow());
        assertEquals(fixture.employees, options.employees().orElseThrow());
        assertEquals(List.of("DEPENDENCIES:7", "EMPLOYEES"), fixture.workflowReads);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DEPENDENCIES:7", "EMPLOYEES"})
    void taskPreparationRetainsOnlySuccessfulEarlierSteps(String failingStep) {
        var fixture = new Fixture();
        fixture.failingStep = failingStep;
        var options = fixture.facade.prepareTaskForm(7);
        assertEquals(failingStep.equals("EMPLOYEES"), options.dependencies().isPresent());
        assertTrue(options.employees().isEmpty());
        assertEquals(failingStep.equals("EMPLOYEES") ? List.of("DEPENDENCIES:7", "EMPLOYEES")
                : List.of("DEPENDENCIES:7"), fixture.workflowReads);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void taskPreparationRequiresPersistedProjectId(int id) {
        var fixture = new Fixture();
        assertThrows(IllegalArgumentException.class, () -> fixture.facade.prepareTaskForm(id));
        assertTrue(fixture.workflowReads.isEmpty());
    }

    @ParameterizedTest
    @EnumSource(ProjectManagementFacade.GanttStatus.class)
    void ganttPreparationPreservesFailureStageAndQueryOrder(ProjectManagementFacade.GanttStatus status) {
        var fixture = new Fixture();
        fixture.datesMissing = status == ProjectManagementFacade.GanttStatus.DATES_NOT_FOUND;
        if (status == ProjectManagementFacade.GanttStatus.DATES_UNAVAILABLE) {
            fixture.failingStep = "DATES:7";
        }
        if (status == ProjectManagementFacade.GanttStatus.TASKS_UNAVAILABLE) {
            fixture.failingStep = "GANTT:7";
        }
        var data = fixture.facade.getProjectGanttData(7);
        assertEquals(status, data.status());
        boolean datesLoaded = status == ProjectManagementFacade.GanttStatus.READY
                || status == ProjectManagementFacade.GanttStatus.TASKS_UNAVAILABLE;
        assertEquals(datesLoaded, data.dates().isPresent());
        assertEquals(status == ProjectManagementFacade.GanttStatus.READY ? 1 : 0, data.tasks().size());
        assertEquals(datesLoaded ? List.of("DATES:7", "GANTT:7") : List.of("DATES:7"), fixture.workflowReads);
    }

    @Test
    void invalidChartDataIsReportedAsTaskLoadingFailure() {
        var fixture = new Fixture();
        fixture.invalidChartTasks = true;
        assertEquals(ProjectManagementFacade.GanttStatus.TASKS_UNAVAILABLE,
                fixture.facade.getProjectGanttData(7).status());
    }

    @Test
    void summariesSelectRoleSpecificQueriesAndIgnoreUnknownRoles() {
        var fixture = new Fixture();
        assertEquals(1, fixture.facade.getProjectSummaries("ADMIN_AUTH", 0).size());
        assertEquals(1, fixture.facade.getProjectSummaries("EMPLOYEE_AUTH", 41).size());
        assertTrue(fixture.facade.getProjectSummaries("UNKNOWN", 41).isEmpty());
        assertTrue(fixture.facade.getProjectSummaries(null, 41).isEmpty());
        assertEquals(List.of("ADMIN_SUMMARIES", "EMPLOYEE_SUMMARIES:41"), fixture.workflowReads);
    }

    @Test
    void summaryFailurePropagatesToExistingControllerErrorHandling() {
        var fixture = new Fixture();
        fixture.failingStep = "ADMIN_SUMMARIES";
        assertThrows(IllegalStateException.class, () -> fixture.facade.getProjectSummaries("ADMIN_AUTH", 0));
    }

    @Test
    void aggregateCreationDelegatesWholeBatchThenPublishesEachTask() {
        var fixture = new Fixture();
        var project = new ProjectRepository.NewProject(7, "P", DATE, DATE, 1, 5);
        var first = new TaskRepository.NewTask(7, "First", DATE, DATE, 1, "#000000", "", 12);
        var second = new TaskRepository.NewTask(7, "Second", DATE, DATE, 1, "#000000", "", 12);
        var batch = new ArrayList<>(List.of(first, second));
        var payloads = new ArrayList<Object>();
        Observer observer = (kind, payload) -> {
            assertEquals(List.of("CREATE"), fixture.workflowReads);
            assertEquals("TASK_ADDED", kind);
            assertEquals(project, fixture.createdProject);
            assertEquals(List.of(first, second), fixture.createdTasks);
            payloads.add(payload);
            batch.clear(); // Notification listeners cannot change the batch being published.
        };
        var subject = ProjectSubject.getInstance();
        subject.attach(observer);
        try {
            assertEquals(ProjectRepository.CreationResult.CREATED, fixture.facade.createProjectWithTasks(project, batch));
            assertEquals(List.of(first, second), payloads);
            assertThrows(UnsupportedOperationException.class, () -> fixture.createdTasks.clear());
        } finally {
            subject.detach(observer);
        }
    }

    @ParameterizedTest
    @EnumSource(value = ProjectRepository.CreationResult.class, names = "CREATED", mode = EnumSource.Mode.EXCLUDE)
    void aggregateRejectionPublishesNothing(ProjectRepository.CreationResult result) {
        var fixture = new Fixture();
        fixture.creationResult = result;
        var events = new ArrayList<Object>();
        Observer observer = (kind, payload) -> events.add(payload);
        var subject = ProjectSubject.getInstance();
        subject.attach(observer);
        try {
            var project = new ProjectRepository.NewProject(7, "P", DATE, DATE, 1, 5);
            var task = new TaskRepository.NewTask(7, "T", DATE, DATE, 1, "#000000", "", 12);
            assertEquals(result, fixture.facade.createProjectWithTasks(project, List.of(task)));
            assertTrue(events.isEmpty());
        } finally {
            subject.detach(observer);
        }
    }

    @Test
    void aggregateFailureAndEmptyCreationPublishNothing() {
        var fixture = new Fixture();
        var events = new ArrayList<Object>();
        Observer observer = (kind, payload) -> events.add(payload);
        var subject = ProjectSubject.getInstance();
        subject.attach(observer);
        try {
            var project = new ProjectRepository.NewProject(7, "P", DATE, DATE, 1, 5);
            assertEquals(ProjectRepository.CreationResult.CREATED, fixture.facade.createProjectWithTasks(project, List.of()));
            fixture.failingStep = "CREATE";
            assertThrows(IllegalStateException.class, () -> fixture.facade.createProjectWithTasks(project,
                    List.of(new TaskRepository.NewTask(7, "T", DATE, DATE, 1, "#000000", "", 12))));
            assertTrue(events.isEmpty());
            assertThrows(IllegalArgumentException.class, () -> fixture.facade.createProjectWithTasks(null, List.of()));
            assertThrows(IllegalArgumentException.class, () -> fixture.facade.createProjectWithTasks(project, null));
            assertThrows(IllegalArgumentException.class, () -> fixture.facade.createProjectWithTasks(project,
                    java.util.Arrays.asList((TaskRepository.NewTask) null)));
        } finally {
            subject.detach(observer);
        }
    }

    @Test
    void aggregateObserverFailureDoesNotReportFailedSaveOrPreventNextPublication() {
        var fixture = new Fixture();
        var payloads = new ArrayList<Object>();
        Observer observer = (kind, payload) -> {
            payloads.add(payload);
            throw new IllegalStateException("Subscriber failure");
        };
        var subject = ProjectSubject.getInstance();
        subject.attach(observer);
        try {
            var project = new ProjectRepository.NewProject(7, "P", DATE, DATE, 1, 5);
            var tasks = List.of(new TaskRepository.NewTask(7, "First", DATE, DATE, 1, "#000000", "", 12),
                    new TaskRepository.NewTask(7, "Second", DATE, DATE, 1, "#000000", "", 12));
            assertEquals(ProjectRepository.CreationResult.CREATED, fixture.facade.createProjectWithTasks(project, tasks));
            assertEquals(tasks, payloads);
        } finally {
            subject.detach(observer);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"EMPLOYEE_AUTH", "UNKNOWN", "", "admin_auth"})
    @NullSource
    void assignmentRequiresAdminBeforeAnyRepositoryAccess(String role) {
        var fixture = new Fixture();
        var events = new ArrayList<Object>();
        Observer observer = (kind, payload) -> events.add(payload);
        var subject = ProjectSubject.getInstance();
        subject.attach(observer);
        try {
            // Invalid arguments must not bypass the authorization check either.
            assertThrows(SecurityException.class, () -> fixture.facade.assignTaskToEmployee(role, 0, null, 0));
            assertTrue(fixture.workflowReads.isEmpty());
            assertNull(fixture.lastAssignment);
            assertTrue(events.isEmpty());
        } finally {
            subject.detach(observer);
        }
    }

    @ParameterizedTest
    @EnumSource(TaskRepository.AssignmentResult.class)
    void assignmentPropagatesResultAndPublishesOnlyCommittedChanges(TaskRepository.AssignmentResult result) {
        var fixture = new Fixture();
        fixture.assignmentResult = result;
        var assignment = new TaskRepository.TaskAssignment(7, "Shared", 12);
        var events = new ArrayList<Object>();
        Observer observer = (kind, payload) -> {
            assertEquals("TASK_ASSIGNED", kind);
            assertEquals(List.of("ASSIGN"), fixture.workflowReads);
            assertEquals(assignment, fixture.lastAssignment);
            events.add(payload);
        };
        var subject = ProjectSubject.getInstance();
        subject.attach(observer);
        try {
            assertEquals(result, fixture.facade.assignTaskToEmployee("ADMIN_AUTH", 7, "Shared", 12));
            assertEquals(assignment, fixture.lastAssignment);
            assertEquals(List.of("ASSIGN"), fixture.workflowReads);
            assertEquals(result == TaskRepository.AssignmentResult.ASSIGNED ? List.of(assignment) : List.of(), events);
        } finally {
            subject.detach(observer);
        }
    }

    @Test
    void invalidAssignmentsNeverReachRepositoryOrPublish() {
        var fixture = new Fixture();
        var events = new ArrayList<Object>();
        Observer observer = (kind, payload) -> events.add(payload);
        var subject = ProjectSubject.getInstance();
        subject.attach(observer);
        try {
            for (int id : new int[]{0, -1}) {
                assertThrows(IllegalArgumentException.class,
                        () -> fixture.facade.assignTaskToEmployee("ADMIN_AUTH", id, "Shared", 12));
                assertThrows(IllegalArgumentException.class,
                        () -> fixture.facade.assignTaskToEmployee("ADMIN_AUTH", 7, "Shared", id));
            }
            for (String name : java.util.Arrays.asList(null, "", " ", "x".repeat(501))) {
                assertThrows(IllegalArgumentException.class,
                        () -> fixture.facade.assignTaskToEmployee("ADMIN_AUTH", 7, name, 12));
            }
            assertTrue(fixture.workflowReads.isEmpty());
            assertNull(fixture.lastAssignment);
            assertTrue(events.isEmpty());
        } finally {
            subject.detach(observer);
        }
    }

    @Test
    void failedAssignmentPublishesNothing() {
        var fixture = new Fixture();
        fixture.failingStep = "ASSIGN";
        var events = new ArrayList<Object>();
        Observer observer = (kind, payload) -> events.add(payload);
        var subject = ProjectSubject.getInstance();
        subject.attach(observer);
        try {
            assertThrows(IllegalStateException.class,
                    () -> fixture.facade.assignTaskToEmployee("ADMIN_AUTH", 7, "Shared", 12));
            assertEquals(List.of("ASSIGN"), fixture.workflowReads);
            assertTrue(events.isEmpty());
        } finally {
            subject.detach(observer);
        }
    }

    @Test
    void assignmentObserverFailurePreservesSuccessAndPublishesOnce() {
        var fixture = new Fixture();
        var events = new ArrayList<Object>();
        Observer observer = (kind, payload) -> {
            assertEquals("TASK_ASSIGNED", kind);
            events.add(payload);
            throw new IllegalStateException("Subscriber failure");
        };
        var subject = ProjectSubject.getInstance();
        subject.attach(observer);
        try {
            assertEquals(TaskRepository.AssignmentResult.ASSIGNED,
                    fixture.facade.assignTaskToEmployee("ADMIN_AUTH", 7, "Shared", 12));
            assertEquals(List.of(new TaskRepository.TaskAssignment(7, "Shared", 12)), events);
            fixture.assignmentResult = TaskRepository.AssignmentResult.UNCHANGED;
            assertEquals(TaskRepository.AssignmentResult.UNCHANGED,
                    fixture.facade.assignTaskToEmployee("ADMIN_AUTH", 7, "Shared", 12));
            assertEquals(1, events.size());
        } finally {
            subject.detach(observer);
        }
    }

    enum Section { PROJECTS, EMPLOYEES, CLIENTS }

    private static final class Fixture {
        List<ProjectOverview> projects = List.of(new ProjectOverview(7, "Active project", DATE, DATE.plusDays(2), 3));
        List<Employee> employees = List.of(new Employee("12", "Employee", "Developer"));
        List<Client> clients = List.of(new Client("5", "Client", "Contact"));
        final EnumSet<Section> failures = EnumSet.noneOf(Section.class);
        final List<Section> reads = new ArrayList<>();
        final List<String> workflowReads = new ArrayList<>();
        String failingStep;
        boolean datesMissing;
        boolean invalidChartTasks;
        TaskRepository.TaskAssignment lastAssignment;
        TaskRepository.AssignmentResult assignmentResult = TaskRepository.AssignmentResult.ASSIGNED;
        ProjectRepository.NewProject createdProject;
        List<TaskRepository.NewTask> createdTasks;
        ProjectRepository.CreationResult creationResult = ProjectRepository.CreationResult.CREATED;

        final ProjectRepository projectRepository = new ProjectRepository() {
            @Override public List<ProjectOverview> findActiveForAdmin() { return read(Section.PROJECTS, projects); }
            @Override public List<ProjectOverview> findAssignedForEmployee(int id) { throw unexpected(); }
            @Override public List<ProjectSummary> findAllSummariesForAdmin() {
                workflow("ADMIN_SUMMARIES");
                return projects.stream().map(project -> new ProjectSummary(project, 5, "Client")).toList();
            }
            @Override public List<ProjectSummary> findSummariesForEmployee(int id) {
                workflow("EMPLOYEE_SUMMARIES:" + id);
                return projects.stream().map(project -> new ProjectSummary(project, 5, "Client")).toList();
            }
            @Override public Optional<ProjectDates> findDatesById(int id) {
                workflow("DATES:" + id);
                return datesMissing ? Optional.empty() : Optional.of(new ProjectDates(DATE, DATE.plusDays(2)));
            }
            @Override public int suggestNextId() {
                workflow("ID");
                return 73;
            }
            @Override public CreationResult addWithTasks(NewProject project, List<TaskRepository.NewTask> tasks) {
                workflow("CREATE");
                createdProject = project;
                createdTasks = tasks;
                return creationResult;
            }
            @Override public void add(NewProject project) { throw unexpected(); }
        };

        final EmployeeRepository employeeRepository = new EmployeeRepository() {
            @Override public List<Employee> findAll() { return read(Section.EMPLOYEES, employees); }
            @Override public int suggestNextId() { throw unexpected(); }
            @Override public void add(Employee employee, String gender, String username, String password) {
                throw unexpected();
            }
        };

        final ClientRepository clientRepository = new ClientRepository() {
            @Override public List<Client> findAll() { return read(Section.CLIENTS, clients); }
            @Override public int suggestNextId() { throw unexpected(); }
            @Override public void add(Client client) { throw unexpected(); }
        };

        final TaskRepository taskRepository = new TaskRepository() {
            @Override public List<App.dao.entities.Task> findByProjectId(int id) { throw unexpected(); }
            @Override public List<String> findDependencyNamesByProjectId(int id) {
                workflow("DEPENDENCIES:" + id);
                return List.of("Dependency");
            }
            @Override public List<GanttTask> findGanttTasksByProjectId(int id) {
                workflow("GANTT:" + id);
                if (invalidChartTasks) {
                    throw new IllegalArgumentException("Invalid chart data");
                }
                return List.of(new GanttTask("Task", DATE, DATE.plusDays(1), "#000000"));
            }
            @Override public AssignmentResult assignEmployee(int projectId, String taskName, int employeeId) {
                workflow("ASSIGN");
                lastAssignment = new TaskAssignment(projectId, taskName, employeeId);
                return assignmentResult;
            }
            @Override public CreateResult add(NewTask task) { throw unexpected(); }
            @Override public MutationResult updateProgress(int id, String name, String progress) { throw unexpected(); }
            @Override public MutationResult delete(int id, String name) { throw unexpected(); }
        };

        final ProjectManagementFacade facade =
                new ProjectManagementFacade(projectRepository, employeeRepository, clientRepository, taskRepository);

        private <T> List<T> read(Section section, List<T> rows) {
            reads.add(section);
            workflow(section.name());
            if (failures.contains(section)) {
                throw new IllegalStateException("Simulated " + section + " failure");
            }
            return rows;
        }

        private void workflow(String step) {
            workflowReads.add(step);
            if (step.equals(failingStep)) {
                throw new IllegalStateException("Simulated " + step + " failure");
            }
        }

        private AssertionError unexpected() {
            return new AssertionError("Dashboard called an unrelated repository operation");
        }
    }
}
