package App.dao.entities;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TaskLeafMetricsTest {

    private static Task taskWithMetrics(String time, String progress) {
        Task task = new Task.Builder("Sample Task").build();
        task.setTaskTime(time);
        task.setTaskProgress(progress);
        return task;
    }

    // Verify integer parsing for normal, boundary (0, -1), and padded duration strings
    @ParameterizedTest(name = "Valid numeric duration \"{0}\" -> {1}")
    @CsvSource({
            "0, 0",
            "1, 1",
            "8, 8",
            "1000, 1000",
            "-1, -1",
            "' 12 ', 12"
    })
    void validNumericDurationIsParsed(String input, int expected) {
        assertEquals(expected, taskWithMetrics(input, "0").getDuration());
    }

    // Ensure malformed or missing durations default to 0 instead of throwing NumberFormatException
    @ParameterizedTest(name = "Invalid duration \"{0}\" falls back to 0")
    @NullSource
    @ValueSource(strings = {"", "   ", "abc", "1.5", "12h"})
    void invalidDurationReturnsZero(String input) {
        assertEquals(0, taskWithMetrics(input, "0").getDuration());
    }

    // Check progress parsing at the 0% and 100% boundaries as well as percentage strings
    @ParameterizedTest(name = "Boundary and normal progress \"{0}\" -> {1}")
    @CsvSource({
            "0, 0.0",
            "1, 1.0",
            "50, 50.0",
            "50%, 50.0",
            "0%, 0.0",
            "100%, 100.0",
            "12.5%, 12.5",
            "' 40 % ', 40.0",
            "99, 99.0",
            "100, 100.0",
            "12.5, 12.5",
            "' 40 ', 40.0"
    })
    void validProgressIsParsed(String input, double expected) {
        assertEquals(expected, taskWithMetrics("0", input).getProgress(), 0.0001);
    }

    // Document current behavior for numeric values just outside 0..100 (parsed without clamping)
    @ParameterizedTest(name = "Out-of-range numeric progress \"{0}\" -> {1}")
    @CsvSource({
            "-1, -1.0",
            "101, 101.0"
    })
    void outOfRangeNumericProgressIsParsedAsIs(String input, double expected) {
        assertEquals(expected, taskWithMetrics("0", input).getProgress(), 0.0001);
    }

    // Ensure non-numeric or blank progress strings safely fall back to 0.0
    @ParameterizedTest(name = "Invalid progress \"{0}\" falls back to 0.0")
    @NullSource
    @ValueSource(strings = {"", "   ", "abc", "%", "50%%", "50%abc"})
    void invalidProgressReturnsZero(String input) {
        assertEquals(0.0, taskWithMetrics("0", input).getProgress(), 0.0001);
    }

    // Verify ProjectItem.getTitle() delegates to the task name
    @Test
    @DisplayName("getTitle() returns the task name")
    void getTitleReturnsTaskName() {
        Task task = new Task.Builder("Architecture").build();

        assertEquals("Architecture", task.getTitle());
    }
}
