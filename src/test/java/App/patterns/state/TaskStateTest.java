package App.patterns.state;

import App.dao.entities.Project;
import App.dao.entities.Task;
import App.models.composite.ProjectItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class TaskStateTest {
    @Test
    void initialStatePreservesConstructorAndBuilderDefaults() {
        Task empty = new Task();
        assertNull(empty.getTaskProgress());
        assertEquals("Pending", empty.getStatusName());
        Task built = new Task.Builder("Task").build();
        assertEquals("0", built.getTaskProgress());
        assertEquals("Pending", built.getStatusName());
        empty.next();
        assertEquals("InProgress", empty.getStatusName());
    }

    @Test
    void nextDelegatesThroughTheWholeLifecycle() {
        Task task = new Task.Builder("Task").build();
        task.next();
        assertEquals("InProgress", task.getStatusName());
        assertEquals("1%", task.getTaskProgress());
        task.next();
        assertEquals("Completed", task.getStatusName());
        assertEquals("100%", task.getTaskProgress());
        task.next();
        assertEquals("Completed", task.getStatusName());
        assertEquals("100%", task.getTaskProgress());
    }

    @ParameterizedTest
    @CsvSource({"0,Pending", "0%,Pending", "-0,Pending", "0.001%,InProgress",
            "1,InProgress", "75%,InProgress", "99.999,InProgress", "100,Completed", "100.0%,Completed"})
    void builderAndSetterMapProgressWithoutNormalisingIt(String raw, String status) {
        Task task = new Task.Builder("Task").taskProgress(raw).build();
        assertEquals(raw, task.getTaskProgress());
        assertEquals(status, task.getStatusName());
        task.setTaskProgress("0%");
        assertEquals("Pending", task.getStatusName());
        task.setTaskProgress(raw);
        assertEquals(raw, task.getTaskProgress());
        assertEquals(status, task.getStatusName());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "0", " 0% "})
    void cancellingPendingPreservesTheExactRepresentation(String raw) {
        Task task = new Task.Builder("Task").taskProgress(raw).build();
        task.cancel();
        assertEquals(raw, task.getTaskProgress());
        assertEquals("Pending", task.getStatusName());
    }

    @ParameterizedTest
    @ValueSource(strings = {"75", "75%", " 25.5% "})
    void cancellingInProgressResetsUnfinishedWorkAndCanRestart(String raw) {
        Task task = new Task.Builder("Task").taskProgress(raw).build();
        task.cancel();
        assertEquals("0%", task.getTaskProgress());
        assertEquals("Pending", task.getStatusName());
        task.next();
        assertEquals("InProgress", task.getStatusName());
        task.next();
        assertEquals("Completed", task.getStatusName());
    }

    @ParameterizedTest
    @ValueSource(strings = {"100", "100%", " 100.00% "})
    void completedNextPreservesRawProgressAndCancelIsRejected(String raw) {
        Task task = new Task.Builder("Task").taskProgress(raw).build();
        task.next();
        assertThrows(IllegalStateException.class, task::cancel);
        assertEquals(raw, task.getTaskProgress());
        assertEquals("Completed", task.getStatusName());
        // Existing setter remains a data update, rather than a lifecycle command.
        task.setTaskProgress("25%");
        assertEquals("InProgress", task.getStatusName());
    }

    @ParameterizedTest
    @ValueSource(strings = {"bad", "Pending", "Completed", "%", "75%%", "NaN", "Infinity",
            "-0.01%", "100.01%", "1e2", "0x1p2", "1 0%"})
    void unsupportedProgressIsPreservedButCannotDriveLifecycle(String raw) {
        Task task = new Task.Builder("Task").taskProgress(raw).build();
        assertThrows(IllegalStateException.class, task::getStatusName);
        assertThrows(IllegalStateException.class, task::next);
        assertThrows(IllegalStateException.class, task::cancel);
        assertEquals(raw, task.getTaskProgress());
        task.setTaskProgress("75%");
        task.next();
        assertEquals("Completed", task.getStatusName());
    }

    @Test
    void unrelatedOrStaleStateCannotForceATransition() {
        Task task = new Task();
        assertThrows(IllegalStateException.class, () -> new InProgressState().next(task));
        assertThrows(IllegalStateException.class, () -> new PendingState().next(task));
        assertThrows(IllegalStateException.class, () -> task.transitionTo(null, new CompletedState(), "100%"));
        assertThrows(NullPointerException.class, () -> task.transitionTo(null, null, "0%"));
        assertNull(task.getTaskProgress());
        assertEquals("Pending", task.getStatusName());
    }

    @Test
    void concreteStateNamesMatchThePlan() {
        assertEquals("Pending", new PendingState().getStatusName());
        assertEquals("InProgress", new InProgressState().getStatusName());
        assertEquals("Completed", new CompletedState().getStatusName());
    }

    @Test
    void builderFieldsAndCompositeLeafBehaviourRemainUnchanged() {
        Task task = new Task.Builder("Task").taskTime("8").taskProgress("75")
                .taskStartDate("start").taskEndDate("end").taskColor("blue")
                .taskDependency("dependency").taskAssigned("employee").build();
        ProjectItem leaf = task;
        Project project = new Project("Project", "start", "end");
        project.add(leaf);
        assertEquals("Task", leaf.getTitle());
        assertEquals(8, project.getDuration());
        assertEquals(75.0, project.getProgress());
        task.next();
        assertEquals(100.0, leaf.getProgress());
        assertEquals(100.0, project.getProgress());
        assertEquals("start", task.getTaskStartDate());
        assertEquals("end", task.getTaskEndDate());
        assertEquals("blue", task.getTaskColor());
        assertEquals("dependency", task.getTaskDependency());
        assertEquals("employee", task.getTaskAssigned());
        assertEquals("employee", task.getTaskAssinged());
        assertEquals("8", task.getTaskTime());
        assertThrows(IllegalArgumentException.class, () -> new Task.Builder(" ").build());
    }

    @ParameterizedTest
    @CsvSource({"0,0.0", "0%,0.0", "75,75.0", "75%,75.0",
            "100,100.0", "100%,100.0", "25.5,25.5", "' 25.5% ',25.5"})
    void compositeReadsNumericProgressWithOrWithoutSuffix(String raw, double expected) {
        Task task = new Task.Builder("Task").taskProgress(raw).build();
        Project project = new Project();
        project.add(task);
        project.add(new Task.Builder("Other").taskProgress("25%").build());
        assertEquals(expected, task.getProgress());
        assertEquals((expected + 25.0) / 2, project.getProgress());
        assertEquals(raw, task.getTaskProgress());
        task.setTaskProgress(raw);
        assertEquals(expected, task.getProgress());
        assertEquals(raw, task.getTaskProgress());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "bad", "Pending", "%", "75%%", "1 0%"})
    void malformedCompositeProgressStillSafelyReturnsZero(String raw) {
        Task task = new Task.Builder("Task").taskProgress(raw).build();
        assertEquals(0.0, task.getProgress());
        assertEquals(raw, task.getTaskProgress());
        task.setTaskProgress("75%");
        task.setTaskProgress(raw);
        assertEquals(0.0, task.getProgress());
        assertEquals(raw, task.getTaskProgress());
    }

    @Test
    void compositeAggregatesProgressThroughoutLifecycleTransitions() {
        Task task = new Task.Builder("Task").build();
        Project project = new Project();
        project.add(task);
        project.add(new Task.Builder("Other").taskProgress("50").build());
        Project parent = new Project();
        parent.add(project);
        assertEquals(0.0, task.getProgress());
        assertEquals(25.0, parent.getProgress());
        task.next();
        assertEquals("1%", task.getTaskProgress());
        assertEquals(1.0, task.getProgress());
        assertEquals(25.5, project.getProgress());
        assertEquals(25.5, parent.getProgress());
        task.next();
        assertEquals("100%", task.getTaskProgress());
        assertEquals(100.0, task.getProgress());
        assertEquals(75.0, project.getProgress());
        assertEquals(75.0, parent.getProgress());
    }
}
