package org.tbk.spring.lnurl.security.test.app3;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.Import;
import org.tbk.spring.lnurl.security.test.shared.LnurlAuthTestConfig;
import org.tbk.spring.lnurl.security.ui.LoginPagePollingOptions;

import java.time.Duration;

/**
 * Test application using the default login page of {@link org.tbk.spring.lnurl.security.LnurlAuthConfigurer}.
 */
@SpringBootApplication(proxyBeanMethods = false)
@Import(LnurlAuthTestConfig.class)
public class LnurlAuthTestApplicationWithLoginPage {

    /**
     * The url users are redirected to after a successful login.
     */
    public static final String TARGET_URL = "/authenticated";

    /**
     * Short intervals so that browser tests do not have to wait long.
     */
    public static final LoginPagePollingOptions POLLING_OPTIONS = new LoginPagePollingOptions(Duration.ofMillis(50), Duration.ofMillis(100), 20);

    public static void main(String[] args) {
        new SpringApplicationBuilder()
                .sources(LnurlAuthTestApplicationWithLoginPage.class)
                .web(WebApplicationType.SERVLET)
                .profiles("test")
                .run(args);
    }
}
