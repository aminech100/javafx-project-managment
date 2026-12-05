package App.patterns.adapter;

import App.chart.GanttChartController.ExtraData;
import App.dao.repositories.ProjectRepository;
import App.dao.repositories.TaskRepository;
import App.services.ProjectManagementFacade;
import javafx.scene.chart.XYChart;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.function.ToDoubleBiFunction;

/**
 * Concrete Object Adapter in the GoF Adapter pattern.
 * Wraps the incompatible ProjectManagementFacade.GanttData (LocalDate + raw color strings)
 * and adapts it to the GanttChartDataSource target interface expected by JavaFX GanttChartController.
 */
public class FacadeGanttDataAdapter implements GanttChartDataSource {

    private final ProjectManagementFacade.GanttData adaptee;
    private final Date lowerBound;
    private final Date upperBound;
    private final List<AdaptedTaskEntry> entries;

    public FacadeGanttDataAdapter(ProjectManagementFacade.GanttData adaptee) {
        this.adaptee = Objects.requireNonNull(adaptee, "GanttData adaptee must not be null");
        if (adaptee.status() != ProjectManagementFacade.GanttStatus.READY) {
            throw new IllegalStateException("GanttData is not READY: " + adaptee.status());
        }
        ProjectRepository.ProjectDates dates = adaptee.dates()
                .orElseThrow(() -> new IllegalStateException("Project dates are missing"));
        this.lowerBound = java.sql.Date.valueOf(dates.startDate());
        this.upperBound = java.sql.Date.valueOf(dates.endDate());
        this.entries = adaptTasks(adaptee.tasks());
    }

    private static List<AdaptedTaskEntry> adaptTasks(List<TaskRepository.GanttTask> tasks) {
        List<AdaptedTaskEntry> adapted = new ArrayList<>(tasks.size());
        for (TaskRepository.GanttTask task : tasks) {
            String hexColor = toRgbHex(Color.valueOf(task.color()));
            Date start = java.sql.Date.valueOf(task.startDate());
            Date end = java.sql.Date.valueOf(task.endDate());
            adapted.add(new AdaptedTaskEntry(task.name(), start, end, hexColor));
        }
        return List.copyOf(adapted);
    }

    private static String toRgbHex(Color color) {
        return String.format("#%02X%02X%02X",
                (int) (color.getRed() * 255),
                (int) (color.getGreen() * 255),
                (int) (color.getBlue() * 255));
    }

    @Override
    public Date getLowerBound() {
        return new Date(lowerBound.getTime());
    }

    @Override
    public Date getUpperBound() {
        return new Date(upperBound.getTime());
    }

    @Override
    public List<String> getCategoryNames() {
        return entries.stream()
                .map(AdaptedTaskEntry::name)
                .distinct()
                .toList();
    }

    @Override
    public List<XYChart.Series<Date, String>> buildSeries(ToDoubleBiFunction<Date, Date> barLengthCalculator) {
        Objects.requireNonNull(barLengthCalculator, "Bar length calculator must not be null");
        List<XYChart.Series<Date, String>> result = new ArrayList<>(entries.size());
        for (AdaptedTaskEntry entry : entries) {
            double length = barLengthCalculator.applyAsDouble(entry.start(), entry.end());
            XYChart.Series<Date, String> series = new XYChart.Series<>();
            series.getData().add(new XYChart.Data<>(entry.start(), entry.name(), new ExtraData(length, entry.hexColor())));
            result.add(series);
        }
        return result;
    }

    ProjectManagementFacade.GanttData getAdaptee() {
        return adaptee;
    }

    private record AdaptedTaskEntry(String name, Date start, Date end, String hexColor) {}
}
