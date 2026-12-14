package mx.novashop.store.shared;

/** 503: una integración externa no está configurada o no responde. */
public class ServiceUnavailableException extends RuntimeException {

    private final String userMessage;

    public ServiceUnavailableException(String userMessage) {
        super(userMessage);
        this.userMessage = userMessage;
    }

    public String getUserMessage() {
        return userMessage;
    }
}
