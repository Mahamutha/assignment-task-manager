package event;

/** The names of the events the service announces. */
public final class EventType {

    public static final String CREATED = "CREATED";
    public static final String UPDATED = "UPDATED";
    public static final String COMPLETED = "COMPLETED";
    public static final String DELETED = "DELETED";

    private EventType() {
    }
}
