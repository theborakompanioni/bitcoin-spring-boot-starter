package org.tbk.electrum;

/**
 * The daemon could not be reached or did not respond in time.
 */
public class ElectrumTransportException extends ElectrumException {

    public ElectrumTransportException(String message, Throwable cause) {
        super(message, cause);
    }
}
