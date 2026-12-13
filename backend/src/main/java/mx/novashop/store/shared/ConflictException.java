package mx.novashop.store.shared;

/** 409 semántico: la operación no aplica al estado actual del recurso. */
public class ConflictException extends RuntimeException {

    private final String title;
    private final String userMessage;

    public ConflictException(String title, String userMessage) {
        super(userMessage);
        this.title = title;
        this.userMessage = userMessage;
    }

    public String getTitle() {
        return title;
    }

    public String getUserMessage() {
        return userMessage;
    }
}
