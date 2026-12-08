package org.tbk.spring.lnurl.security.session;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.serializer.support.DeserializingConverter;
import org.springframework.core.serializer.support.SerializingConverter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.tbk.lnurl.simple.auth.SimpleK1;

import java.io.InputStream;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.instanceOf;
import static org.hamcrest.Matchers.is;

/**
 * Sessions are persisted with java serialization (e.g. by spring-session-jdbc). These tests ensure
 * that logged-in users stay logged in when dependencies are upgraded.
 */
class LnurlAuthSessionTokenSerializationTest {

    private static final String K1_HEX = "e2af6254a8df433264fa23f67eb8188635d15ce883e8fc020989d5f82ae6f11e";

    @Test
    void itShouldDeserializeSecurityContextPersistedWithPreviousSpringSecurityVersion() throws Exception {
        // serialized with spring-security v7.1.1 (spring-boot v4.1.1) - see `assertAuthenticated` for its content
        byte[] serialized;
        try (InputStream in = new ClassPathResource("session/security-context-spring-security-7.1.1.bin").getInputStream()) {
            serialized = in.readAllBytes();
        }

        Object deserialized = new DeserializingConverter().convert(serialized);

        assertThat(deserialized, is(instanceOf(SecurityContext.class)));
        assertAuthenticated((SecurityContext) deserialized);
    }

    @Test
    void itShouldSerializeAndDeserializeSecurityContext() {
        User user = new User("lnurl-auth-user", "", List.of(new SimpleGrantedAuthority("ROLE_USER")));
        LnurlAuthSessionToken token = new LnurlAuthSessionToken(SimpleK1.fromHex(K1_HEX), user, user.getAuthorities());

        byte[] serialized = new SerializingConverter().convert(new SecurityContextImpl(token));
        Object deserialized = new DeserializingConverter().convert(serialized);

        assertThat(deserialized, is(instanceOf(SecurityContext.class)));
        SecurityContext context = (SecurityContext) deserialized;
        assertThat(context.getAuthentication(), is(instanceOf(LnurlAuthSessionToken.class)));
        LnurlAuthSessionToken deserializedToken = (LnurlAuthSessionToken) context.getAuthentication();
        assertThat(deserializedToken.isAuthenticated(), is(true));
        assertThat(deserializedToken.getK1().toHex(), is(K1_HEX));
        assertThat(deserializedToken.getName(), is("lnurl-auth-user"));
    }

    private static void assertAuthenticated(SecurityContext context) {
        assertThat(context.getAuthentication(), is(instanceOf(LnurlAuthSessionToken.class)));

        LnurlAuthSessionToken token = (LnurlAuthSessionToken) context.getAuthentication();
        assertThat(token.isAuthenticated(), is(true));
        assertThat(token.getK1().toHex(), is(K1_HEX));
        assertThat(token.getName(), is("lnurl-auth-user"));
        assertThat(AuthorityUtils.authorityListToSet(token.getAuthorities()), containsInAnyOrder("ROLE_USER"));

        assertThat(token.getPrincipal(), is(instanceOf(UserDetails.class)));
        UserDetails principal = (UserDetails) token.getPrincipal();
        assertThat(principal.getUsername(), is("lnurl-auth-user"));
        assertThat(principal.isEnabled(), is(true));
        assertThat(principal.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList(), containsInAnyOrder("ROLE_USER"));

        assertThat(token.getDetails(), is(instanceOf(WebAuthenticationDetails.class)));
        WebAuthenticationDetails details = (WebAuthenticationDetails) token.getDetails();
        assertThat(details.getRemoteAddress(), is("127.0.0.1"));
        assertThat(details.getSessionId(), is("session-id"));
    }
}
