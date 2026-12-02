package App.dao.entities;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TaskBuilderTest {

    // Check that setting all builder fields copies every value into the created Task
    @Test
    @DisplayName("Valid partition: all fields are properly assigned via Builder")
    void buildWithAllFields() {
        Task task = new Task.Builder("Design UI")
                .taskTime("5")
                .taskStartDate("2026-11-20")
                .taskEndDate("2026-11-25")
                .taskProgress("50")
                .taskColor("#FF5733")
                .taskDependency("Setup")
                .taskAssigned("Amine")
                .build();

        assertEquals("Design UI", task.getTaskName());
        assertEquals("5", task.getTaskTime());
        assertEquals("2026-11-20", task.getTaskStartDate());
        assertEquals("2026-11-25", task.getTaskEndDate());
        assertEquals("50", task.getTaskProgress());
        assertEquals("#FF5733", task.getTaskColor());
        assertEquals("Setup", task.getTaskDependency());
        assertEquals("Amine", task.getTaskAssigned());
    }


    @Test
    @DisplayName("Backward compatibility: getTaskAssinged() mirrors getTaskAssigned()")
    void legacyAccessorMatchesAssigned() {
        Task task = new Task.Builder("Backend API").taskAssigned("Aymane").build();

        assertEquals(task.getTaskAssigned(), task.getTaskAssinged());
    }

    // Make sure optional fields get safe defaults when only the task name is provided
    @Test
    @DisplayName("Default values: optional fields receive safe defaults when omitted")
    void buildWithDefaultValues() {
        Task task = new Task.Builder("Setup Environment").build();

        assertEquals("Setup Environment", task.getTaskName());
        assertEquals("0", task.getTaskTime());
        assertEquals("0", task.getTaskProgress());
        assertEquals("#000000", task.getTaskColor());
        assertEquals("", task.getTaskStartDate());
        assertEquals("", task.getTaskEndDate());
        assertEquals("", task.getTaskDependency());
        assertEquals("", task.getTaskAssigned());
    }

    // Boundary check: the shortest valid non-empty task name (1 char) should be accepted
    @Test
    @DisplayName("Boundary value: single-character task name is accepted")
    void minimalValidName() {
        Task task = new Task.Builder("A").build();

        assertEquals("A", task.getTaskName());
    }

    // Reject invalid task names (null, empty, whitespace) at build time
    @ParameterizedTest(name = "Invalid partition: taskName = \"{0}\" throws IllegalArgumentException")
    @NullSource
    @ValueSource(strings = {"", " ", "   ", "\t", "\n"})
    void invalidNameThrowsIllegalArgumentException(String invalidName) {
        assertThrows(IllegalArgumentException.class, () -> new Task.Builder(invalidName).build());
    }

    // Verify fluent chaining by checking that builder setters return the same builder object
    @Test
    @DisplayName("Fluent interface: configuration methods return the same Builder instance")
    void fluentBuilderReturnsSameInstance() {
        Task.Builder builder = new Task.Builder("Refactor");

        assertSame(builder, builder.taskTime("4"));
        assertSame(builder, builder.taskProgress("25"));
        assertSame(builder, builder.taskColor("#123456"));
    }

    // Make sure reusing a builder creates a fresh Task instance each time
    @Test
    @DisplayName("Independence: calling build() twice produces distinct Task instances")
    void buildProducesDistinctInstances() {
        Task.Builder builder = new Task.Builder("Review");

        assertNotSame(builder.build(), builder.build());
    }

    // Confirm progress can still be updated after creation (used when editing cells in the UI)
    @Test
    @DisplayName("POJO mutability: setTaskProgress updates progress after construction")
    void setTaskProgressUpdatesValue() {
        Task task = new Task.Builder("Code Review").taskProgress("20").build();

        task.setTaskProgress("80");

        assertEquals("80", task.getTaskProgress());
    }
}
