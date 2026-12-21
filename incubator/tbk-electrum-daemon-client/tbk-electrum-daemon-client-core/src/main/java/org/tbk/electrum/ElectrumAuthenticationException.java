package org.tbk.electrum;

/**
 * The daemon rejected the rpc credentials (http status 401 or 403).
 */
public class ElectrumAuthenticationException extends ElectrumException {

    private final int statusCode;

    public ElectrumAuthenticationException(int statusCode) {
        super("Authentication failed with http status " + statusCode);
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
