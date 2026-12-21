package org.tbk.electrum;

import org.jspecify.annotations.Nullable;
import java.util.Optional;

/**
 * The daemon returned an error, e.g. for an unknown wallet or insufficient funds.
 */
public class ElectrumRpcException extends ElectrumException {

    private final int code;

    @Nullable
    private final String daemonException;

    public ElectrumRpcException(int code, String message, @Nullable String daemonException) {
        super(message);
        this.code = code;
        this.daemonException = daemonException;
    }

    public int getCode() {
        return code;
    }

    /**
     * The python exception raised in the daemon, e.g. {@code NotEnoughFunds()}.
     */
    public Optional<String> getDaemonException() {
        return Optional.ofNullable(daemonException);
    }

    @Override
    public String toString() {
        return "%s: %s (code %d)%s".formatted(getClass().getName(), getMessage(), code,
                daemonException == null ? "" : " - " + daemonException);
    }
}
