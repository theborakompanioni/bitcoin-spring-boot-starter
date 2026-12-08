package org.tbk.lnurl.auth;

/**
 * Creates k1 values and keeps track of their validity.
 *
 * <p>Implementations shared by multiple application instances must implement {@link #reserve(K1)} atomically
 * across all instances, otherwise a k1 could be used more than once.
 */
public interface K1Manager extends K1Factory {

    boolean isValid(K1 k1);

    void invalidate(K1 k1);

    /**
     * Atomically reserves a valid k1 for exclusive use, e.g. by an authentication attempt.
     * The k1 stays valid until it is either invalidated or expires.
     *
     * @param k1 the k1 value
     * @return {@code true} if the k1 is valid and was not reserved, {@code false} otherwise
     * @see #release(K1)
     */
    boolean reserve(K1 k1);

    /**
     * Ends a reservation made with {@link #reserve(K1)}, so that the k1 can be reserved again.
     * Does nothing if the k1 is not reserved.
     *
     * @param k1 the k1 value
     */
    void release(K1 k1);
}
