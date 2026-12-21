package org.tbk.electrum;

/**
 * Base class of all exceptions thrown by {@link ElectrumDaemon}.
 */
public class ElectrumException extends RuntimeException {

    public ElectrumException(String message) {
        super(message);
    }

    public ElectrumException(String message, Throwable cause) {
        super(message, cause);
    }
}
