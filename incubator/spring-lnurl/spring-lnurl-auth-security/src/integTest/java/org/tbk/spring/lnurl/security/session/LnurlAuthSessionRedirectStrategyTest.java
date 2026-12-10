package org.tbk.spring.lnurl.security.session;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;

class LnurlAuthSessionRedirectStrategyTest {

    private final LnurlAuthSessionRedirectStrategy sut = new LnurlAuthSessionRedirectStrategy();

    private JsonNode sendJsonRedirect(String url) throws Exception {
        return sendJsonRedirect(url, MediaType.APPLICATION_JSON_VALUE);
    }

    private JsonNode sendJsonRedirect(String url, String accept) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(HttpHeaders.ACCEPT, accept);
        MockHttpServletResponse response = new MockHttpServletResponse();

        sut.sendRedirect(request, response, url);

        assertThat(response.getStatus(), is(200));
        return JsonMapper.builder().build().readTree(response.getContentAsString());
    }

    @Test
    void itShouldWriteLocationAsJson() throws Exception {
        JsonNode body = sendJsonRedirect("/target?a=b");

        assertThat(body.get("status").asString(), is("OK"));
        assertThat(body.get("headers").get("location").asString(), is("/target?a=b"));
    }

    @Test
    void itShouldNotAllowUrlToAlterJsonStructure() throws Exception {
        String url = "/target?x=\",\"location\":\"https://evil.example\\\n";

        JsonNode body = sendJsonRedirect(url);

        assertThat(body.get("headers").size(), is(1));
        assertThat(body.get("headers").get("location").asString(), is(url));
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/json;charset=UTF-8", "application/json, text/plain, */*", "APPLICATION/JSON",
            "text/html;q=0.5, application/json", "application/json, text/html"})
    void itShouldWriteLocationAsJsonIfJsonIsPreferred(String accept) throws Exception {
        JsonNode body = sendJsonRedirect("/target", accept);

        assertThat(body.get("headers").get("location").asString(), is("/target"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"text/html", "*/*", "text/html, application/json", "not a media type",
            "application/json;q=0", "application/json;q=0.5, text/html"})
    void itShouldRedirectIfClientDoesNotPreferJson(String accept) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (accept != null) {
            request.addHeader(HttpHeaders.ACCEPT, accept);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();

        sut.sendRedirect(request, response, "/target");

        assertThat(response.getStatus(), is(302));
        assertThat(response.getRedirectedUrl(), is("/target"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"https://evil.example/target", "//evil.example/target", "/\\evil.example/target",
            "\\\\evil.example", "http://localhost:8080/target", "https://localhost/target", "javascript:alert(1)"})
    void itShouldNotRedirectToOtherOrigins(String url) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        sut.sendRedirect(request, response, url);

        assertThat(response.getRedirectedUrl(), is("/"));
        assertThat(sendJsonRedirect(url).get("headers").get("location").asString(), is("/"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/target", "target", "http://localhost/target?a=b", "HTTP://LOCALHOST:80/target", "/target?url=//evil.example"})
    void itShouldRedirectToSameOrigin(String url) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        sut.sendRedirect(request, response, url);

        assertThat(response.getRedirectedUrl(), is(url));
    }
}
