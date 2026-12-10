package org.tbk.spring.lnurl.security.ui;

import org.junit.jupiter.api.Test;
import org.tbk.lnurl.Lnurl;
import org.tbk.lnurl.simple.SimpleLnurl;
import org.tbk.spring.lnurl.security.ui.LoginPageRenderer.Html;
import org.tbk.spring.lnurl.security.ui.LoginPageRenderer.LoginForm;
import org.tbk.spring.lnurl.security.ui.LoginPageRenderer.Message;

import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LoginPageRendererTest {

    private static final Lnurl LNURL = SimpleLnurl.fromUri(URI.create("https://example.com/lnurl-auth/wallet/login?tag=login&k1=00"));

    private static final LoginPagePollingOptions POLLING = new LoginPagePollingOptions(Duration.ofMillis(10), Duration.ofMillis(200), 30);

    private final LoginPageRenderer sut = new LoginPageRenderer();

    private static LoginForm form(Message message) {
        return new LoginForm("/login", "/login?stylesheet=default", "/login?script=default", "/session/migrate?redirect=/a&b", "/session/events", LNURL, POLLING, message);
    }

    @Test
    void itShouldEscapeValuesButNotHtml() {
        String result = LoginPageRenderer.render("<p title=\"{{title}}\">{{text}}</p>{{html}}", Map.of(
                "title", "\"><script>",
                "text", "<b>&</b>",
                "html", new Html("<br>")
        ));

        assertThat(result, is("<p title=\"&quot;&gt;&lt;script&gt;\">&lt;b&gt;&amp;&lt;/b&gt;</p><br>"));
    }

    @Test
    void itShouldNotInterpretInsertedValuesAsPlaceholders() {
        String result = LoginPageRenderer.render("{{a}}{{b}}", Map.of("a", "{{b}}", "b", "x"));

        assertThat(result, is("{{b}}x"));
    }

    @Test
    void itShouldFailOnPlaceholderWithoutValue() {
        assertThrows(IllegalArgumentException.class, () -> LoginPageRenderer.render("{{missing}}", Map.of()));
    }

    @Test
    void itShouldRenderLoginForm() {
        String html = sut.renderLoginForm(form(null));

        assertThat(html, not(containsString("{{")));
        assertThat(html, containsString("href=\"/login?stylesheet=default\""));
        assertThat(html, containsString("src=\"/login?script=default\""));
        assertThat(html, containsString("data-login-url=\"/login\""));
        assertThat(html, containsString("data-session-events-url=\"/session/events\""));
        assertThat(html, containsString("data-session-migration-url=\"/session/migrate?redirect=/a&amp;b\""));
        assertThat(html, containsString("data-initial-delay=\"10\""));
        assertThat(html, containsString("data-polling-interval=\"200\""));
        assertThat(html, containsString("data-max-attempts=\"30\""));
        assertThat(html, containsString("href=\"lightning:" + LNURL.toLnurlString() + "\""));
        assertThat(html, containsString("value=\"" + LNURL.toLnurlString() + "\""));
        assertThat(html, containsString("<img src=\"data:image/png;base64,"));
        assertThat(html, not(containsString("class=\"message")));
    }

    @Test
    void itShouldRenderEscapedMessages() {
        String error = sut.renderLoginForm(form(new Message(Message.Type.ERROR, "<script>alert(1)</script>")));
        assertThat(error, containsString("<p class=\"message error\" role=\"alert\">&lt;script&gt;alert(1)&lt;/script&gt;</p>"));

        String info = sut.renderLoginForm(form(new Message(Message.Type.INFO, "You have been logged out.")));
        assertThat(info, containsString("<p class=\"message info\" role=\"status\">You have been logged out.</p>"));
    }

    @Test
    void itShouldRenderAuthenticatedPageWithoutChallengeAndScript() {
        String html = sut.renderAuthenticated("/login?stylesheet=default");

        assertThat(html, not(containsString("{{")));
        assertThat(html, containsString("You are successfully logged in."));
        assertThat(html, not(containsString("lnurl1")));
        assertThat(html, not(containsString("<script")));
    }

    @Test
    void everyElementReferencedByScriptExistsInLoginForm() {
        Matcher matcher = Pattern.compile("getElementById\\('([^']+)'\\)").matcher(sut.script());
        Set<String> referencedIds = new LinkedHashSet<>();
        while (matcher.find()) {
            referencedIds.add(matcher.group(1));
        }

        String html = sut.renderLoginForm(form(null));

        assertThat(referencedIds, hasSize(greaterThanOrEqualTo(5)));
        for (String id : referencedIds) {
            assertThat(html, containsString("id=\"%s\"".formatted(id)));
        }
    }
}
