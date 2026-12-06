package App.patterns.adapter;

import javafx.scene.chart.XYChart;

import java.util.Date;
import java.util.List;
import java.util.function.ToDoubleBiFunction;

/**
 * Target interface in the GoF Object Adapter pattern.
 * Defines the chart-ready contract expected by the JavaFX Gantt chart view,
 * hiding the repository/facade LocalDate and raw task color representations.
 */
public interface GanttChartDataSource {

    /**
     * @return the lower bound date for the Gantt DateAxis
     */
    Date getLowerBound();

    /**
     * @return the upper bound date for the Gantt DateAxis
     */
    Date getUpperBound();

    /**
     * @return distinct task names in display order for the CategoryAxis
     */
    List<String> getCategoryNames();

    /**
     * Builds JavaFX XYChart series with ExtraData durations and hex colors.
     *
     * @param barLengthCalculator function computing display bar length from (startDate, endDate)
     * @return list of chart series ready to be added to GanttChartController
     */
    List<XYChart.Series<Date, String>> buildSeries(ToDoubleBiFunction<Date, Date> barLengthCalculator);
}
