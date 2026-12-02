package App.dao.entities;

import App.models.composite.ProjectItem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectCompositeTest {

    private static Task createTask(String name, String time, String progress) {
        return new Task.Builder(name)
                .taskTime(time)
                .taskProgress(progress)
                .build();
    }

    // Boundary check: an empty project must return 0 without dividing by zero
    @Test
    @DisplayName("Boundary: empty project has 0 duration and 0.0 progress")
    void emptyProjectHasZeroMetrics() {
        Project project = new Project("Empty Project", "2026-01-01", "2026-01-10");

        assertEquals(0, project.getDuration());
        assertEquals(0.0, project.getProgress(), 0.0001);
        assertTrue(project.getItems().isEmpty());
    }

    // With one child task, the project should match that task's duration and progress
    @Test
    @DisplayName("Single leaf: project metrics match its unique task")
    void singleLeafProject() {
        Project project = new Project("Alpha", "2026-01-01", "2026-02-01");
        project.add(createTask("Design", "7", "40"));

        assertEquals(7, project.getDuration());
        assertEquals(40.0, project.getProgress(), 0.0001);
    }

    // Verify aggregation across multiple tasks: sum of durations and average of progress
    @Test
    @DisplayName("Multiple leaves: duration is summed and progress is averaged")
    void multipleLeavesAggregation() {
        Project project = new Project("Beta", "2026-01-01", "2026-03-01");
        project.add(createTask("Database", "5", "100"));
        project.add(createTask("Backend", "15", "50"));

        assertEquals(20, project.getDuration());
        assertEquals(75.0, project.getProgress(), 0.0001);
    }

    // Core Composite check: verify recursive calculation when a project contains a sub-project
    @Test
    @DisplayName("Nested composites: metrics are computed recursively across sub-projects")
    void nestedCompositeHierarchy() {
        Project mainProject = new Project("ERP System", "2026-01-01", "2026-06-01");
        Project frontendModule = new Project("Frontend Module", "2026-02-01", "2026-04-01");
        frontendModule.add(createTask("Login UI", "10", "80"));

        mainProject.add(createTask("Database Schema", "5", "100"));
        mainProject.add(createTask("API Endpoints", "15", "50"));
        mainProject.add(frontendModule);

        assertEquals(30, mainProject.getDuration());
        assertEquals((100.0 + 50.0 + 80.0) / 3.0, mainProject.getProgress(), 0.0001);
    }

    // Edge case: an empty sub-project still counts as a child with 0% progress in the average
    @Test
    @DisplayName("Empty sub-project contributes 0 duration and 0.0 progress to parent average")
    void emptySubProjectCountsInParentAverage() {
        Project parent = new Project("Parent", "", "");
        parent.add(createTask("Task 1", "4", "100"));
        parent.add(new Project("Empty Sub", "", ""));

        assertEquals(4, parent.getDuration());
        assertEquals(50.0, parent.getProgress(), 0.0001);
    }

    // Guard against null children so aggregate loops never hit a NullPointerException
    @Test
    @DisplayName("Defensive check: add(null) is ignored")
    void addNullIsIgnored() {
        Project project = new Project("Safe Project", "", "");

        project.add(null);

        assertTrue(project.getItems().isEmpty());
    }

    // Make sure removing a child recalculates the project's duration and progress
    @Test
    @DisplayName("Dynamic removal: remove() updates aggregated duration and progress")
    void removeUpdatesMetrics() {
        Project project = new Project("Dynamic", "", "");
        Task t1 = createTask("T1", "5", "100");
        Task t2 = createTask("T2", "5", "0");
        project.add(t1);
        project.add(t2);

        project.remove(t1);

        assertEquals(5, project.getDuration());
        assertEquals(0.0, project.getProgress(), 0.0001);
    }

    // Protect internal children list so callers must go through add() and remove()
    @Test
    @DisplayName("Encapsulation: getItems() returns an unmodifiable list")
    void getItemsReturnsUnmodifiableList() {
        Project project = new Project("Encapsulated", "", "");

        assertThrows(UnsupportedOperationException.class,
                () -> project.getItems().add(createTask("Intruder", "1", "10")));
    }

    // Confirm clients can treat a Task and a Project identically through ProjectItem
    @Test
    @DisplayName("Polymorphism: Leaf and Composite are treated uniformly via ProjectItem")
    void uniformTreatmentThroughProjectItem() {
        Project project = new Project("Unified", "", "");
        project.add(createTask("Subtask", "3", "30"));

        ProjectItem leaf = createTask("Standalone", "2", "20");
        ProjectItem composite = project;

        assertEquals("Standalone", leaf.getTitle());
        assertEquals(2, leaf.getDuration());
        assertEquals("Unified", composite.getTitle());
        assertEquals(3, composite.getDuration());
    }

    // Verify hierarchical console output indents children under their parent project
    @Test
    @DisplayName("Tree display: print() indents child tasks under their parent project")
    void printOutputsIndentedHierarchy() {
        Project project = new Project("Root", "", "");
        project.add(createTask("Child", "3", "30"));

        PrintStream originalOut = System.out;
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        System.setOut(new PrintStream(buffer, true, StandardCharsets.UTF_8));
        try {
            project.print("");
        } finally {
            System.setOut(originalOut);
        }

        String[] lines = buffer.toString(StandardCharsets.UTF_8).split("\\R");
        assertEquals(2, lines.length);
        assertTrue(lines[0].startsWith("+ [Project] Root"));
        assertTrue(lines[1].startsWith("    - [Task] Child"));
    }
}
