package org.tbk.lnurl.auth;

/**
 * Stores k1 values that are valid for authentication.
 *
 * <p>Implementations shared by multiple application instances (e.g. backed by a database or Redis) must
 * implement {@link #reserve(K1)} atomically across all instances, otherwise a k1 could be used more than once.
 */
public interface K1Cache {

    void put(K1 k1);

    boolean isPresent(K1 k1);

    void remove(K1 k1);

    /**
     * Atomically reserves a k1 for exclusive use, e.g. by an authentication attempt.
     *
     * <p>A reservation must neither extend the lifetime of the k1 nor remove it: the k1 stays present
     * until it is either removed (k1 has been used) or expires. A reservation is ended with {@link #release(K1)}.
     *
     * @param k1 the k1 value
     * @return {@code true} if the k1 is present and was not reserved, {@code false} otherwise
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
