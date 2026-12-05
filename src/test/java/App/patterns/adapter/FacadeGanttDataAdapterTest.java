package App.patterns.adapter;

import App.chart.GanttChartController.ExtraData;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import App.services.ProjectManagementFacade;
import javafx.scene.chart.XYChart;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FacadeGanttDataAdapterTest {

    private static final LocalDate START = LocalDate.of(2026, 3, 1);
    private static final LocalDate MID = LocalDate.of(2026, 3, 10);
    private static final LocalDate END = LocalDate.of(2026, 3, 20);

    private static ProjectManagementFacade.GanttData readyData(List<TaskRepository.GanttTask> tasks) {
        return new ProjectManagementFacade.GanttData(
                ProjectManagementFacade.GanttStatus.READY,
                Optional.of(new ProjectRepository.ProjectDates(START, END)),
                tasks);
    }

    // Verify LocalDate bounds, color hex formatting, distinct categories, and XYChart.Series creation
    @Test
    @DisplayName("Adapts READY GanttData into chart bounds, distinct categories, and XYChart series")
    void adaptsReadyGanttDataToChartSeries() {
        ProjectManagementFacade.GanttData adaptee = readyData(List.of(
                new TaskRepository.GanttTask("Design", START, MID, "#ff0000"),
                new TaskRepository.GanttTask("Design", MID, END, "0x00ff00ff"),
                new TaskRepository.GanttTask("Testing", MID, END, "#0000ff")
        ));

        GanttChartDataSource adapter = new FacadeGanttDataAdapter(adaptee);

        assertEquals(java.sql.Date.valueOf(START), adapter.getLowerBound());
        assertEquals(java.sql.Date.valueOf(END), adapter.getUpperBound());
        assertEquals(List.of("Design", "Testing"), adapter.getCategoryNames());

        List<XYChart.Series<Date, String>> seriesList = adapter.buildSeries(
                (s, e) -> (double) (e.getTime() - s.getTime()) / (24L * 60 * 60 * 1000));
        assertEquals(3, seriesList.size());

        XYChart.Data<Date, String> firstPoint = seriesList.get(0).getData().get(0);
        assertEquals(java.sql.Date.valueOf(START), firstPoint.getXValue());
        assertEquals("Design", firstPoint.getYValue());
        ExtraData extra = assertInstanceOf(ExtraData.class, firstPoint.getExtraValue());
        assertEquals("#FF0000", extra.getStyleClass());
        assertEquals(9.0, extra.getlength(), 0.0001);

        ExtraData secondExtra = assertInstanceOf(ExtraData.class, seriesList.get(1).getData().get(0).getExtraValue());
        assertEquals("#00FF00", secondExtra.getStyleClass());
    }

    // Boundary check: a project with zero tasks produces empty categories and empty series
    @Test
    @DisplayName("Empty task list adapts cleanly to empty categories and series")
    void handlesEmptyTaskList() {
        GanttChartDataSource adapter = new FacadeGanttDataAdapter(readyData(List.of()));

        assertTrue(adapter.getCategoryNames().isEmpty());
        assertTrue(adapter.buildSeries((s, e) -> 0.0).isEmpty());
    }

    // Reject non-READY GanttData statuses before attempting chart adaptation
    @Test
    @DisplayName("Throws IllegalStateException when GanttData is not READY")
    void rejectsNonReadyGanttData() {
        ProjectManagementFacade.GanttData unavailable = new ProjectManagementFacade.GanttData(
                ProjectManagementFacade.GanttStatus.TASKS_UNAVAILABLE,
                Optional.of(new ProjectRepository.ProjectDates(START, END)),
                List.of());

        assertThrows(IllegalStateException.class, () -> new FacadeGanttDataAdapter(unavailable));
    }

    // Invalid task color strings fail fast with IllegalArgumentException during adaptation
    @Test
    @DisplayName("Throws IllegalArgumentException on malformed task color string")
    void rejectsInvalidColorString() {
        ProjectManagementFacade.GanttData badColor = readyData(List.of(
                new TaskRepository.GanttTask("Broken", START, MID, "not-a-color")
        ));

        assertThrows(IllegalArgumentException.class, () -> new FacadeGanttDataAdapter(badColor));
    }

    // Defensive null checks on constructor adaptee and buildSeries axis
    @Test
    @DisplayName("Rejects null adaptee and null DateAxis")
    void rejectsNullArguments() {
        assertThrows(NullPointerException.class, () -> new FacadeGanttDataAdapter(null));

        GanttChartDataSource adapter = new FacadeGanttDataAdapter(readyData(List.of()));
        assertThrows(NullPointerException.class, () -> adapter.buildSeries(null));
    }
}
