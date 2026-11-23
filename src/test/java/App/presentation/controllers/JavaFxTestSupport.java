package App.presentation.controllers;

import javafx.application.Platform;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

final class JavaFxTestSupport {
    private static final CountDownLatch ready = new CountDownLatch(1);

    private static boolean started;

    private JavaFxTestSupport() {
    }

    static void onJavaFxThread(ThrowingAction action) throws Exception {
        startJavaFx();
        assertTrue(ready.await(15, TimeUnit.SECONDS), "JavaFX did not start");
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    private static synchronized void startJavaFx() {
        if (!started) {
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                ready.countDown();
            });
            started = true;
        }
    }

    @FunctionalInterface
    interface ThrowingAction {
        void run() throws Exception;
    }
}
