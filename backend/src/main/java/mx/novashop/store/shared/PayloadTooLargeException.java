package mx.novashop.store.shared;

/** 413: archivo o cuerpo demasiado grande, con mensaje amigable. */
public class PayloadTooLargeException extends RuntimeException {

    private final String userMessage;

    public PayloadTooLargeException(String userMessage) {
        super(userMessage);
        this.userMessage = userMessage;
    }

    public String getUserMessage() {
        return userMessage;
    }
}
