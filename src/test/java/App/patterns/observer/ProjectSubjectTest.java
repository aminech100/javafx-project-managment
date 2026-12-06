package App.patterns.observer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProjectSubjectTest {

    private final ProjectSubject subject = ProjectSubject.getInstance();
    private final List<Observer> registeredObservers = new ArrayList<>();

    private <T extends Observer> T register(T observer) {
        subject.attach(observer);
        registeredObservers.add(observer);
        return observer;
    }

    // Detach test observers after each test so the shared Singleton stays clean
    @AfterEach
    void tearDown() {
        for (Observer observer : registeredObservers) {
            subject.detach(observer);
        }
        registeredObservers.clear();
    }

    private static final class RecordingObserver implements Observer {
        final List<String> events = new ArrayList<>();
        final List<Object> payloads = new ArrayList<>();
        final String label;
        final List<String> sharedOrder;

        RecordingObserver(String label, List<String> sharedOrder) {
            this.label = label;
            this.sharedOrder = sharedOrder;
        }

        @Override
        public void update(String eventType, Object data) {
            events.add(eventType);
            payloads.add(data);
            if (sharedOrder != null) {
                sharedOrder.add(label);
            }
        }
    }

    // Verify ProjectSubject enforces a single shared instance across the app
    @Test
    @DisplayName("Singleton: getInstance() always returns the same instance")
    void singletonReturnsSameInstance() {
        assertSame(ProjectSubject.getInstance(), ProjectSubject.getInstance());
    }

    // Check that an attached observer receives both the event name and the payload object
    @Test
    @DisplayName("Notification: attached observer receives event type and payload")
    void notifyDeliversEventAndPayload() {
        RecordingObserver observer = register(new RecordingObserver("obs1", null));
        Object payload = new Object();

        subject.notifyObservers("TASK_UPDATED", payload);

        assertEquals(List.of("TASK_UPDATED"), observer.events);
        assertSame(payload, observer.payloads.get(0));
    }

    // Verify broadcasting delivers the same event to every subscribed observer
    @Test
    @DisplayName("Broadcast: all attached observers are notified")
    void notifyReachesAllAttachedObservers() {
        RecordingObserver first = register(new RecordingObserver("first", null));
        RecordingObserver second = register(new RecordingObserver("second", null));

        subject.notifyObservers("TASK_DELETED", "Task A");

        assertEquals(1, first.events.size());
        assertEquals(1, second.events.size());
    }

    // Confirm observers are called in the order they were attached
    @Test
    @DisplayName("Ordering: observers are notified in attachment order")
    void observersAreNotifiedInOrder() {
        List<String> order = new ArrayList<>();
        register(new RecordingObserver("first", order));
        register(new RecordingObserver("second", order));

        subject.notifyObservers("TASK_ADDED", null);

        assertEquals(List.of("first", "second"), order);
    }

    // Prevent duplicate notifications if the same observer attaches more than once
    @Test
    @DisplayName("Idempotence: attaching the same observer twice notifies it only once")
    void duplicateAttachIsIgnored() {
        RecordingObserver observer = register(new RecordingObserver("obs", null));
        subject.attach(observer);

        subject.notifyObservers("TASK_UPDATED", null);

        assertEquals(1, observer.events.size());
    }

    // Ignore null observers so notifyObservers() never fails with a NullPointerException
    @Test
    @DisplayName("Defensive check: attach(null) is ignored without breaking notifications")
    void attachNullIsIgnored() {
        RecordingObserver observer = register(new RecordingObserver("obs", null));

        subject.attach(null);
        subject.notifyObservers("TASK_UPDATED", null);

        assertEquals(1, observer.events.size());
    }

    // Verify unsubscribing stops any future notifications to that observer
    @Test
    @DisplayName("Unsubscribe: detached observer no longer receives notifications")
    void detachStopsNotifications() {
        RecordingObserver observer = register(new RecordingObserver("obs", null));

        subject.detach(observer);
        subject.notifyObservers("TASK_UPDATED", null);

        assertTrue(observer.events.isEmpty());
    }

    // Boundary check: detaching an observer that was never attached should be a safe no-op
    @Test
    @DisplayName("Boundary: detaching an unregistered observer is a safe no-op")
    void detachUnknownObserverDoesNothing() {
        subject.detach(new RecordingObserver("unknown", null));
        subject.notifyObservers("TASK_UPDATED", null);
    }

    // Isolation: a throwing subscriber must not prevent subsequent healthy subscribers from being notified
    @Test
    @DisplayName("Fault isolation: throwing subscriber does not block notification of healthy subscribers")
    void throwingSubscriberDoesNotBlockHealthySubscribers() {
        register((eventType, data) -> {
            throw new IllegalStateException("Simulated subscriber crash");
        });
        RecordingObserver healthy = register(new RecordingObserver("healthy", null));
        Object payload = new Object();

        assertDoesNotThrow(() -> subject.notifyObservers("TASK_UPDATED", payload));
        assertEquals(List.of("TASK_UPDATED"), healthy.events);
        assertSame(payload, healthy.payloads.get(0));
    }
}
