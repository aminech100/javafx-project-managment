# AM-5 — Seventh GoF Pattern: Object Adapter (Gantt Chart)

**Branch:** `final/amine-observer-design`  
**Target Interface:** `src/App/patterns/adapter/GanttChartDataSource.java`  
**Concrete Object Adapter:** `src/App/patterns/adapter/FacadeGanttDataAdapter.java`  
**Adaptee:** `ProjectManagementFacade.GanttData` (`LocalDate` + raw color strings)  
**Client:** `src/App/presentation/controllers/ProjectDetailController.java` (`showGanttChart`)  
**Tests:** `src/test/java/App/patterns/adapter/FacadeGanttDataAdapterTest.java`

## 1. Why This Is a Real GoF Object Adapter
- **Incompatible interfaces:** `ProjectManagementFacade.getProjectGanttData()` returns a domain/repository record (`GanttData`) holding `java.time.LocalDate` and raw color strings, whereas JavaFX `GanttChartController` + `DateAxis` require `java.util.Date` bounds, distinct category strings, and `XYChart.Series<Date, String>` carrying `ExtraData(length, "#RRGGBB")`.
- **Observable controller reduction:** Refactoring `ProjectDetailController.showGanttChart()` to depend on `GanttChartDataSource` removed 4 parallel lists (`startDates`, `endDates`, `TaskNames`, `TaskColors`), 2 manual loops, and `toRGBCode(Color)` (**-22 lines** in `ProjectDetailController`).

## 2. Verified Test Execution
Command:
```bash
mvn -o test -Dtest=FacadeGanttDataAdapterTest,ProjectDetailObserverUiTest,ProjectNavigationFacadeTest
```
Observed result:
- `FacadeGanttDataAdapterTest`: **5 / 5 passed** (pure unit tests, no JavaFX Toolkit required)
- `ProjectNavigationFacadeTest`: **12 / 12 passed** (verifies end-to-end `showGanttChart()` rendering)
- `ProjectDetailObserverUiTest`: **4 / 4 passed**
- **Total:** `Tests run: 21, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS`
