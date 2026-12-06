package App.services;

import App.dao.entities.Client;
import App.dao.entities.Employee;
import App.dao.repositories.ClientRepository;
import App.dao.repositories.EmployeeRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectManagementFacadeMockitoReadTest {
    private static final LocalDate DATE = LocalDate.of(2026, 12, 1);
    @Mock ProjectRepository projects;
    @Mock EmployeeRepository employees;
    @Mock ClientRepository clients;
    @Mock TaskRepository tasks;
    private ProjectManagementFacade facade;

    @BeforeEach
    void setUp() {
        facade = new ProjectManagementFacade(projects, employees, clients, tasks);
    }

    @Test
    void dashboardReturnsPreparedRepositoryData() {
        var project = new ProjectRepository.ProjectOverview(7, "Project", DATE, DATE, 1);
        var employee = new Employee("12", "Employee", "Developer");
        var client = new Client("5", "Client", "Contact");
        when(projects.findActiveForAdmin()).thenReturn(List.of(project));
        when(employees.findAll()).thenReturn(List.of(employee));
        when(clients.findAll()).thenReturn(List.of(client));

        var overview = facade.getDashboardOverview();

        assertEquals(List.of(project), overview.projects().orElseThrow());
        assertEquals(List.of(employee), overview.employees().orElseThrow());
        assertEquals(List.of(client), overview.clients().orElseThrow());
    }

    @Test
    void emptyDashboardSectionsAreSuccessfulLoads() {
        when(projects.findActiveForAdmin()).thenReturn(List.of());
        when(employees.findAll()).thenReturn(List.of());
        when(clients.findAll()).thenReturn(List.of());

        var overview = facade.getDashboardOverview();

        assertEquals(Optional.of(List.of()), overview.projects());
        assertEquals(Optional.of(List.of()), overview.employees());
        assertEquals(Optional.of(List.of()), overview.clients());
    }

    @Test
    void dashboardFailureDoesNotHideOtherSuccessfulSections() {
        var employee = new Employee("12", "Employee", "Developer");
        when(projects.findActiveForAdmin()).thenThrow(new IllegalStateException("Read failed"));
        when(employees.findAll()).thenReturn(List.of(employee));
        when(clients.findAll()).thenReturn(List.of());

        var overview = facade.getDashboardOverview();

        assertTrue(overview.projects().isEmpty());
        assertEquals(List.of(employee), overview.employees().orElseThrow());
        assertEquals(Optional.of(List.of()), overview.clients());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ADMIN_AUTH", "EMPLOYEE_AUTH"})
    void summariesUseTheRoleSpecificRepositoryQuery(String role) {
        var summary = new ProjectRepository.ProjectSummary(
                new ProjectRepository.ProjectOverview(7, "Project", DATE, DATE, 1), 5, "Client");
        if ("ADMIN_AUTH".equals(role)) {
            when(projects.findAllSummariesForAdmin()).thenReturn(List.of(summary));
        } else {
            when(projects.findSummariesForEmployee(41)).thenReturn(List.of(summary));
        }

        assertEquals(List.of(summary), facade.getProjectSummaries(role, 41));
        if ("ADMIN_AUTH".equals(role)) {
            verify(projects, never()).findSummariesForEmployee(anyInt());
        } else {
            verify(projects).findSummariesForEmployee(41);
            verify(projects, never()).findAllSummariesForAdmin();
        }
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"UNKNOWN", "admin_auth"})
    void unknownRolesReturnNoSummariesWithoutRepositoryAccess(String role) {
        assertTrue(facade.getProjectSummaries(role, 41).isEmpty());
        verifyNoInteractions(projects, employees, clients, tasks);
    }

    @Test
    void summaryFailurePropagatesUnchanged() {
        var failure = new IllegalStateException("Read failed");
        when(projects.findSummariesForEmployee(41)).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> facade.getProjectSummaries("EMPLOYEE_AUTH", 41)));
    }

    @Test
    void taskFormReturnsScopedDependenciesAndEmployees() {
        var employee = new Employee("12", "Employee", "Developer");
        when(tasks.findDependencyNamesByProjectId(7)).thenReturn(List.of("First task"));
        when(employees.findAll()).thenReturn(List.of(employee));

        var options = facade.prepareTaskForm(7);

        assertEquals(List.of("First task"), options.dependencies().orElseThrow());
        assertEquals(List.of(employee), options.employees().orElseThrow());
        verify(tasks).findDependencyNamesByProjectId(7);
    }

    @Test
    void emptyTaskFormChoicesAreSuccessfulLoads() {
        when(tasks.findDependencyNamesByProjectId(7)).thenReturn(List.of());
        when(employees.findAll()).thenReturn(List.of());
        var options = facade.prepareTaskForm(7);
        assertEquals(Optional.of(List.of()), options.dependencies());
        assertEquals(Optional.of(List.of()), options.employees());
    }

    @Test
    void failedDependencyLoadStopsBeforeEmployeeLookup() {
        when(tasks.findDependencyNamesByProjectId(7)).thenThrow(new IllegalStateException("Read failed"));
        var options = facade.prepareTaskForm(7);
        assertTrue(options.dependencies().isEmpty());
        assertTrue(options.employees().isEmpty());
        verifyNoInteractions(employees);
    }

    @Test
    void failedEmployeeLoadRetainsTaskDependencies() {
        when(tasks.findDependencyNamesByProjectId(7)).thenReturn(List.of("First task"));
        when(employees.findAll()).thenThrow(new IllegalStateException("Read failed"));
        var options = facade.prepareTaskForm(7);
        assertEquals(List.of("First task"), options.dependencies().orElseThrow());
        assertTrue(options.employees().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void invalidTaskFormIdDoesNotAccessRepositories(int id) {
        assertThrows(IllegalArgumentException.class, () -> facade.prepareTaskForm(id));
        verifyNoInteractions(projects, employees, clients, tasks);
    }

    @Test
    void newProjectPreparationReturnsSuggestedIdAndClients() {
        var client = new Client("5", "Client", "Contact");
        when(projects.suggestNextId()).thenReturn(73);
        when(clients.findAll()).thenReturn(List.of(client));
        var options = facade.prepareNewProject();
        assertEquals(73, options.suggestedId().orElseThrow());
        assertEquals(List.of(client), options.clients().orElseThrow());
    }

    @Test
    void failedIdSuggestionStopsBeforeClientLookup() {
        when(projects.suggestNextId()).thenThrow(new IllegalStateException("Read failed"));
        var options = facade.prepareNewProject();
        assertTrue(options.suggestedId().isEmpty());
        assertTrue(options.clients().isEmpty());
        verifyNoInteractions(clients);
    }

    @Test
    void ganttReturnsProjectDatesAndTasks() {
        var dates = new ProjectRepository.ProjectDates(DATE, DATE.plusDays(1));
        var task = new TaskRepository.GanttTask("Task", DATE, DATE, "#000000");
        when(projects.findDatesById(7)).thenReturn(Optional.of(dates));
        when(tasks.findGanttTasksByProjectId(7)).thenReturn(List.of(task));
        var data = facade.getProjectGanttData(7);
        assertEquals(ProjectManagementFacade.GanttStatus.READY, data.status());
        assertEquals(Optional.of(dates), data.dates());
        assertEquals(List.of(task), data.tasks());
    }

    @Test
    void missingGanttDatesAvoidTaskLookup() {
        when(projects.findDatesById(7)).thenReturn(Optional.empty());
        var data = facade.getProjectGanttData(7);
        assertEquals(ProjectManagementFacade.GanttStatus.DATES_NOT_FOUND, data.status());
        assertTrue(data.dates().isEmpty());
        assertTrue(data.tasks().isEmpty());
        verifyNoInteractions(tasks);
    }

    @Test
    void failedGanttDatesAvoidTaskLookup() {
        when(projects.findDatesById(7)).thenThrow(new IllegalStateException("Read failed"));
        var data = facade.getProjectGanttData(7);
        assertEquals(ProjectManagementFacade.GanttStatus.DATES_UNAVAILABLE, data.status());
        assertTrue(data.dates().isEmpty());
        assertTrue(data.tasks().isEmpty());
        verifyNoInteractions(tasks);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void failedOrInvalidGanttTasksRetainProjectDates(boolean invalid) {
        var dates = new ProjectRepository.ProjectDates(DATE, DATE);
        RuntimeException failure = invalid ? new IllegalArgumentException("Invalid chart data")
                : new IllegalStateException("Read failed");
        when(projects.findDatesById(7)).thenReturn(Optional.of(dates));
        when(tasks.findGanttTasksByProjectId(7)).thenThrow(failure);
        var data = facade.getProjectGanttData(7);
        assertEquals(ProjectManagementFacade.GanttStatus.TASKS_UNAVAILABLE, data.status());
        assertEquals(Optional.of(dates), data.dates());
        assertTrue(data.tasks().isEmpty());
    }
}
