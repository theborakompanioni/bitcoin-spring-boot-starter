package org.tbk.spring.lnurl.security.test.app2;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.annotation.Import;
import org.tbk.spring.lnurl.security.test.shared.LnurlAuthTestConfig;

@SpringBootApplication(proxyBeanMethods = false)
@Import(LnurlAuthTestConfig.class)
public class LnurlAuthTestApplicationWithUserDetailsService {

    public static void main(String[] args) {
        new SpringApplicationBuilder()
                .sources(LnurlAuthTestApplicationWithUserDetailsService.class)
                .web(WebApplicationType.SERVLET)
                .profiles("test")
                .run(args);
    }
}