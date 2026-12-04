package App.services;

import App.dao.repositories.ClientRepository;
import App.dao.repositories.EmployeeRepository;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import App.patterns.observer.Observer;
import App.patterns.observer.ProjectSubject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProjectManagementFacadeMockitoWriteTest {
    private static final LocalDate DATE = LocalDate.of(2026, 12, 1);
    private static final ProjectRepository.NewProject PROJECT =
            new ProjectRepository.NewProject(7, "Project", DATE, DATE, 1, 5);
    @Mock ProjectRepository projects;
    @Mock EmployeeRepository employees;
    @Mock ClientRepository clients;
    @Mock TaskRepository tasks;
    @Mock Observer observer;
    private ProjectManagementFacade facade;

    @BeforeEach
    void setUp() {
        facade = new ProjectManagementFacade(projects, employees, clients, tasks);
        ProjectSubject.getInstance().attach(observer);
    }

    @AfterEach
    void detachObserver() {
        ProjectSubject.getInstance().detach(observer);
    }

    @Test
    void assignmentForwardsExactArgumentsAndNotifiesAfterRepositoryReturns() {
        when(tasks.assignEmployee(7, " Shared ", 12)).thenReturn(TaskRepository.AssignmentResult.ASSIGNED);

        assertEquals(TaskRepository.AssignmentResult.ASSIGNED,
                facade.assignTaskToEmployee("ADMIN_AUTH", 7, " Shared ", 12));

        var order = inOrder(tasks, observer);
        order.verify(tasks).assignEmployee(7, " Shared ", 12);
        order.verify(observer).update("TASK_ASSIGNED", new TaskRepository.TaskAssignment(7, " Shared ", 12));
        verifyNoMoreInteractions(observer);
    }

    @ParameterizedTest
    @EnumSource(value = TaskRepository.AssignmentResult.class, names = "ASSIGNED", mode = EnumSource.Mode.EXCLUDE)
    void unchangedOrRejectedAssignmentPropagatesWithoutNotification(TaskRepository.AssignmentResult result) {
        when(tasks.assignEmployee(7, "Shared", 12)).thenReturn(result);
        assertEquals(result, facade.assignTaskToEmployee("ADMIN_AUTH", 7, "Shared", 12));
        verify(tasks).assignEmployee(7, "Shared", 12);
        verify(tasks, never()).updateProgress(anyInt(), anyString(), anyString());
        verifyNoInteractions(observer);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"EMPLOYEE_AUTH", "UNKNOWN", "", "admin_auth"})
    void unauthorizedAssignmentIsRejectedBeforeValidationOrRepositoryAccess(String role) {
        assertThrows(SecurityException.class, () -> facade.assignTaskToEmployee(role, 0, null, 0));
        verifyNoInteractions(projects, employees, clients, tasks, observer);
    }

    @ParameterizedTest
    @MethodSource("invalidAssignments")
    void invalidAssignmentDoesNotPersistOrNotify(int projectId, String name, int employeeId) {
        assertThrows(IllegalArgumentException.class,
                () -> facade.assignTaskToEmployee("ADMIN_AUTH", projectId, name, employeeId));
        verifyNoInteractions(projects, employees, clients, tasks, observer);
    }

    static Stream<Arguments> invalidAssignments() {
        return Stream.of(Arguments.of(0, "Task", 12), Arguments.of(-1, "Task", 12),
                Arguments.of(7, "Task", 0), Arguments.of(7, "Task", -1),
                Arguments.of(7, null, 12), Arguments.of(7, "", 12),
                Arguments.of(7, " ", 12), Arguments.of(7, "x".repeat(501), 12));
    }

    @Test
    void assignmentFailurePropagatesWithoutNotification() {
        var failure = new IllegalStateException("Write failed");
        when(tasks.assignEmployee(7, "Shared", 12)).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> facade.assignTaskToEmployee("ADMIN_AUTH", 7, "Shared", 12)));
        verify(tasks).assignEmployee(7, "Shared", 12);
        verifyNoInteractions(observer);
    }

    @Test
    void assignmentObserverFailureDoesNotUndoSuccessfulResultOrRetryWrite() {
        when(tasks.assignEmployee(7, "Shared", 12)).thenReturn(TaskRepository.AssignmentResult.ASSIGNED);
        doThrow(new IllegalStateException("Subscriber failed"))
                .when(observer).update(eq("TASK_ASSIGNED"), any(TaskRepository.TaskAssignment.class));
        assertEquals(TaskRepository.AssignmentResult.ASSIGNED,
                facade.assignTaskToEmployee("ADMIN_AUTH", 7, "Shared", 12));
        verify(tasks, times(1)).assignEmployee(7, "Shared", 12);
        verify(observer).update("TASK_ASSIGNED", new TaskRepository.TaskAssignment(7, "Shared", 12));
    }

    @Test
    void aggregateCreationUsesOneRepositoryOperationBeforePublishingEachTask() {
        var first = task("First");
        var second = task("Second");
        var batch = List.of(first, second);
        when(projects.addWithTasks(eq(PROJECT), anyList())).thenReturn(ProjectRepository.CreationResult.CREATED);

        assertEquals(ProjectRepository.CreationResult.CREATED, facade.createProjectWithTasks(PROJECT, batch));

        var order = inOrder(projects, observer);
        order.verify(projects).addWithTasks(PROJECT, batch);
        order.verify(observer).update("TASK_ADDED", first);
        order.verify(observer).update("TASK_ADDED", second);
        verify(projects, never()).add(any(ProjectRepository.NewProject.class));
        verifyNoInteractions(tasks, employees, clients);
        verifyNoMoreInteractions(observer);
    }

    @ParameterizedTest
    @EnumSource(value = ProjectRepository.CreationResult.class, names = "CREATED", mode = EnumSource.Mode.EXCLUDE)
    void aggregateRejectionPropagatesWithoutIndividualWritesOrNotifications(ProjectRepository.CreationResult result) {
        var batch = List.of(task("Task"));
        when(projects.addWithTasks(PROJECT, batch)).thenReturn(result);
        assertEquals(result, facade.createProjectWithTasks(PROJECT, batch));
        verify(projects).addWithTasks(PROJECT, batch);
        verify(projects, never()).add(any(ProjectRepository.NewProject.class));
        verifyNoInteractions(tasks, employees, clients, observer);
    }

    @Test
    void aggregateFailurePropagatesWithoutNotificationOrFallbackWrites() {
        var batch = List.of(task("Task"));
        var failure = new IllegalStateException("Write failed");
        when(projects.addWithTasks(PROJECT, batch)).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class,
                () -> facade.createProjectWithTasks(PROJECT, batch)));
        verify(projects).addWithTasks(PROJECT, batch);
        verify(projects, never()).add(any(ProjectRepository.NewProject.class));
        verifyNoInteractions(tasks, observer);
    }

    @Test
    void invalidAggregateNeverReachesRepositoriesOrObservers() {
        assertThrows(IllegalArgumentException.class, () -> facade.createProjectWithTasks(null, List.of()));
        assertThrows(IllegalArgumentException.class, () -> facade.createProjectWithTasks(PROJECT, null));
        assertThrows(IllegalArgumentException.class,
                () -> facade.createProjectWithTasks(PROJECT, Arrays.asList((TaskRepository.NewTask) null)));
        verifyNoInteractions(projects, employees, clients, tasks, observer);
    }

    @Test
    void emptyAggregateIsDelegatedWithoutTaskNotifications() {
        when(projects.addWithTasks(PROJECT, List.of())).thenReturn(ProjectRepository.CreationResult.CREATED);
        assertEquals(ProjectRepository.CreationResult.CREATED, facade.createProjectWithTasks(PROJECT, List.of()));
        verify(projects).addWithTasks(PROJECT, List.of());
        verifyNoInteractions(tasks, observer);
    }

    @Test
    void aggregateObserverFailurePreservesCreatedResultAndAttemptsNextTaskNotification() {
        var first = task("First");
        var second = task("Second");
        var batch = List.of(first, second);
        when(projects.addWithTasks(PROJECT, batch)).thenReturn(ProjectRepository.CreationResult.CREATED);
        doThrow(new IllegalStateException("Subscriber failed")).when(observer).update("TASK_ADDED", first);

        assertEquals(ProjectRepository.CreationResult.CREATED, facade.createProjectWithTasks(PROJECT, batch));

        verify(projects, times(1)).addWithTasks(PROJECT, batch);
        verify(observer).update("TASK_ADDED", first);
        verify(observer).update("TASK_ADDED", second);
        verifyNoMoreInteractions(observer);
    }

    private static TaskRepository.NewTask task(String name) {
        return new TaskRepository.NewTask(7, name, DATE, DATE, 1, "#000000", "", 12);
    }
}
