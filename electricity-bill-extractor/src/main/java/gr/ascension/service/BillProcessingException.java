package gr.ascension.service;

public class BillProcessingException extends RuntimeException {
    public BillProcessingException(String message) {
        super(message);
    }

    public BillProcessingException(String message, Throwable cause) {
        super(message, cause);
    }
}