package org.tbk.lnurl.auth;

import org.tbk.lnurl.Lnurl;

import java.util.Arrays;
import java.util.Optional;

import static java.util.Objects.requireNonNull;

public interface LnurlAuth {

    String LNURL_AUTH_TAG_KEY = "tag";
    String LNURL_AUTH_TAG_PARAM_VALUE = "login";
    String LNURL_AUTH_K1_KEY = "k1";
    String LNURL_AUTH_ACTION_KEY = "action";

    Lnurl toLnurl();

    K1 getK1();

    Optional<Action> getAction();

    enum Action {
        REGISTER("register"), // service will create a new account linked to user's linkingKey.
        LOGIN("login"), // service will log in user to an existing account linked to user's linkingKey.
        LINK("link"), // service will link a user provided linkingKey to user's existing account (if account was not originally created using lnurl-auth).
        AUTH("auth"), // some stateless action which does not require logging in (or possibly even prior registration) will be granted.
        ;

        private final String value;

        Action(String value) {
            this.value = requireNonNull(value);
        }

        public String getValue() {
            return value;
        }

        public static Action parse(String value) {
            return Arrays.stream(Action.values())
                    .filter(it -> equalsIgnoreAsciiCase(it.getValue(), value))
                    .findFirst()
                    .orElseThrow(() -> {
                        String errorMessage = String.format("Unknown value for lnurl-auth action: '%s'", value);
                        return new IllegalArgumentException(errorMessage);
                    });
        }

        // only ASCII letters are compared case-insensitive: unlike `String#equalsIgnoreCase`, non-ASCII
        // characters like KELVIN SIGN (U+212A) are not considered equal to their ASCII counterparts ('k').
        private static boolean equalsIgnoreAsciiCase(String a, String b) {
            if (a == null || b == null || a.length() != b.length()) {
                return false;
            }
            for (int i = 0; i < a.length(); i++) {
                if (toLowerAscii(a.charAt(i)) != toLowerAscii(b.charAt(i))) {
                    return false;
                }
            }
            return true;
        }

        private static char toLowerAscii(char c) {
            return c >= 'A' && c <= 'Z' ? (char) (c + ('a' - 'A')) : c;
        }
    }
}
