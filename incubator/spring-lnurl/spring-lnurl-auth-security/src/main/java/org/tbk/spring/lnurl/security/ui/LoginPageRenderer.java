package org.tbk.spring.lnurl.security.ui;

import org.springframework.core.io.ClassPathResource;
import org.springframework.web.util.HtmlUtils;
import org.tbk.lnurl.Lnurl;

import org.jspecify.annotations.Nullable;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.util.Objects.requireNonNull;

/**
 * Renders the default login page from the templates next to this class.
 *
 * <p>Templates contain placeholders like {@code {{name}}}. Every value is html escaped,
 * except values of type {@link Html} which hold markup created by this class.
 */
final class LoginPageRenderer {

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{(\\w+)}}");
    private static final int QR_CODE_SIZE = 300;

    /**
     * Markup that is inserted into a template as is.
     */
    record Html(String value) {
        Html {
            requireNonNull(value);
        }
    }

    record Message(Type type, String text) {
        enum Type {
            ERROR, INFO
        }

        Message {
            requireNonNull(type);
            requireNonNull(text);
        }
    }

    record LoginForm(String loginUrl,
                     String stylesheetUrl,
                     String scriptUrl,
                     String sessionMigrationUrl,
                     @Nullable String sessionEventsUrl,
                     Lnurl lnurl,
                     LoginPagePollingOptions pollingOptions,
                     @Nullable Message message) {
        LoginForm {
            requireNonNull(loginUrl);
            requireNonNull(stylesheetUrl);
            requireNonNull(scriptUrl);
            requireNonNull(sessionMigrationUrl);
            requireNonNull(lnurl);
            requireNonNull(pollingOptions);
        }
    }

    private final String layoutTemplate = readResource("login.html");
    private final String formTemplate = readResource("login-form.html");
    private final String authenticatedTemplate = readResource("login-authenticated.html");

    private final String stylesheet = readResource("normalize.css")
            + "\n"
            + readResource("login.css");

    private final String script = readResource("login.js");

    String stylesheet() {
        return stylesheet;
    }

    String script() {
        return script;
    }

    String renderLoginForm(LoginForm form) {
        String lnurlString = form.lnurl().toLnurlString();
        Html qrcode = LnurlQrcode.toPngDataUri(form.lnurl(), QR_CODE_SIZE)
                .map(dataUri -> new Html(render("<img src=\"{{src}}\" alt=\"lnurl-auth QR code\" height=\"{{size}}\" width=\"{{size}}\">",
                        Map.of("src", dataUri, "size", QR_CODE_SIZE))))
                .orElseGet(() -> new Html(""));

        Html content = new Html(render(formTemplate, Map.of(
                "loginUrl", form.loginUrl(),
                "sessionMigrationUrl", form.sessionMigrationUrl(),
                "sessionEventsUrl", form.sessionEventsUrl() == null ? "" : form.sessionEventsUrl(),
                "initialDelay", form.pollingOptions().initialDelay().toMillis(),
                "pollingInterval", form.pollingOptions().interval().toMillis(),
                "maxAttempts", form.pollingOptions().maxAttempts(),
                "message", renderMessage(form.message()),
                "lnurl", lnurlString,
                "qrcode", qrcode,
                "scriptUrl", form.scriptUrl()
        )));

        return renderLayout(form.stylesheetUrl(), content);
    }

    String renderAuthenticated(String stylesheetUrl) {
        return renderLayout(stylesheetUrl, new Html(authenticatedTemplate));
    }

    private String renderLayout(String stylesheetUrl, Html content) {
        return render(layoutTemplate, Map.of(
                "stylesheetUrl", stylesheetUrl,
                "content", content
        ));
    }

    private static Html renderMessage(@Nullable Message message) {
        return Optional.ofNullable(message)
                .map(it -> render("<p class=\"message {{type}}\" role=\"{{role}}\">{{text}}</p>", Map.of(
                        "type", it.type().name().toLowerCase(Locale.ROOT),
                        "role", it.type() == Message.Type.ERROR ? "alert" : "status",
                        "text", it.text()
                )))
                .map(Html::new)
                .orElseGet(() -> new Html(""));
    }

    /**
     * Replaces all placeholders in a single pass, so inserted values are never interpreted as placeholders.
     *
     * @throws IllegalArgumentException if a placeholder has no value
     */
    static String render(String template, Map<String, ?> values) {
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder sb = new StringBuilder(template.length());
        while (matcher.find()) {
            String name = matcher.group(1);
            if (!values.containsKey(name)) {
                throw new IllegalArgumentException("No value for placeholder '%s'".formatted(name));
            }
            Object value = values.get(name);
            String replacement = value instanceof Html html ? html.value() : HtmlUtils.htmlEscape(String.valueOf(value));
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private static String readResource(String filename) {
        try {
            return new ClassPathResource(filename, LoginPageRenderer.class).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read resource " + filename, e);
        }
    }
}
