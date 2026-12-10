package org.tbk.spring.lnurl.security.session;

import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.mock.web.MockAsyncContext;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.tbk.lnurl.auth.K1;
import org.tbk.lnurl.auth.SignedLnurlAuth;
import org.tbk.spring.lnurl.security.userdetails.LnurlAuthUserPairingService;

import java.io.IOException;
import java.time.Duration;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static java.util.Objects.requireNonNull;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.tbk.spring.lnurl.security.test.shared.TestWallets.randomK1;

class LnurlAuthSessionEventsFilterTest {
    private static final String EVENTS_URL = "/events";
    private static final String K1_KEY = "k1";
    private static final String RETRY = LnurlAuthSessionEventsFilter.RETRY_EVENT;

    private static final int MAX_STREAMS = 5;

    private final Set<String> pairedK1s = ConcurrentHashMap.newKeySet();

    // k1s reported as paired starting with the second lookup - e.g. signed while the first stream is being opened
    private final Set<String> pairedOnSecondLookup = ConcurrentHashMap.newKeySet();

    private final LnurlAuthUserPairingService pairingService = new LnurlAuthUserPairingService() {
        @Override
        public UserDetails pairUserWithK1(SignedLnurlAuth auth) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<UserDetails> findPairedUserByK1(K1 k1) {
            boolean paired = pairedK1s.contains(k1.toHex());
            if (pairedOnSecondLookup.remove(k1.toHex())) {
                pairedK1s.add(k1.toHex());
            }
            return paired
                    ? Optional.of(User.withUsername("user").password("").build())
                    : Optional.empty();
        }
    };

    private final LnurlAuthSessionEventsBroker broker = new LnurlAuthSessionEventsBroker(MAX_STREAMS);

    private LnurlAuthSessionEventsFilter filter;

    @BeforeEach
    void setUp() {
        filter = new LnurlAuthSessionEventsFilter(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, EVENTS_URL),
                new HttpSessionLnurlAuthK1Repository(K1_KEY), pairingService, broker, Duration.ofSeconds(10));
    }

    private static MockHttpServletRequest eventsRequest(K1 k1) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", EVENTS_URL);
        request.setAsyncSupported(true);
        if (k1 != null) {
            MockHttpSession session = new MockHttpSession();
            session.setAttribute(K1_KEY, k1.toHex());
            request.setSession(session);
        }
        return request;
    }

    private MockHttpServletResponse perform(MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    private static void fire(MockHttpServletRequest request, ListenerCall call) throws IOException {
        MockAsyncContext asyncContext = (MockAsyncContext) requireNonNull(request.getAsyncContext(), "async not started");
        for (AsyncListener listener : asyncContext.getListeners()) {
            call.apply(listener, new AsyncEvent(asyncContext));
        }
    }

    @FunctionalInterface
    private interface ListenerCall {
        void apply(AsyncListener listener, AsyncEvent event) throws IOException;
    }

    @Test
    void itShouldPassOtherRequests() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/other");
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);

        assertThat(chain.getRequest(), is(request));
    }

    @Test
    void itShouldRespondWithNoContentWithoutK1() throws Exception {
        MockHttpServletResponse response = perform(eventsRequest(null));

        assertThat(response.getStatus(), is(204));
        assertThat(broker.subscriberCount(), is(0));
    }

    @Test
    void itShouldRespondWithNoContentOnInvalidK1() throws Exception {
        MockHttpServletRequest request = eventsRequest(null);
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(K1_KEY, "not-hex");
        request.setSession(session);

        assertThat(perform(request).getStatus(), is(204));
    }

    @Test
    void itShouldSendEventOnceWalletAuthenticated() throws Exception {
        K1 k1 = randomK1();
        MockHttpServletRequest request = eventsRequest(k1);
        MockHttpServletResponse response = perform(request);

        assertThat(request.isAsyncStarted(), is(true));
        assertThat(response.getContentType(), startsWith("text/event-stream"));
        assertThat(response.getContentAsString(), is(RETRY));
        assertThat(broker.subscriberCount(), is(1));

        broker.notifyAuthenticated(randomK1());
        assertThat("other k1 does not trigger an event", response.getContentAsString(), is(RETRY));

        broker.notifyAuthenticated(k1);
        assertThat(response.getContentAsString(), is(RETRY + LnurlAuthSessionEventsFilter.AUTHENTICATED_EVENT));
        assertThat("stream completed", request.isAsyncStarted(), is(false));
        assertThat(broker.subscriberCount(), is(0));

        broker.notifyAuthenticated(k1);
        assertThat("event is sent only once", response.getContentAsString(), is(RETRY + LnurlAuthSessionEventsFilter.AUTHENTICATED_EVENT));
    }

    @Test
    void itShouldNotifyAllStreamsOfK1() throws Exception {
        K1 k1 = randomK1();
        MockHttpServletRequest request1 = eventsRequest(k1);
        MockHttpServletRequest request2 = eventsRequest(k1);
        MockHttpServletResponse response1 = perform(request1);
        MockHttpServletResponse response2 = perform(request2);
        assertThat(broker.subscriberCount(), is(2));

        broker.notifyAuthenticated(k1);

        assertThat(response1.getContentAsString(), endsWith(LnurlAuthSessionEventsFilter.AUTHENTICATED_EVENT));
        assertThat(response2.getContentAsString(), endsWith(LnurlAuthSessionEventsFilter.AUTHENTICATED_EVENT));
        assertThat(broker.subscriberCount(), is(0));
    }

    @Test
    void itShouldSendEventImmediatelyIfAlreadyPaired() throws Exception {
        K1 k1 = randomK1();
        pairedK1s.add(k1.toHex());

        MockHttpServletRequest request = eventsRequest(k1);
        MockHttpServletResponse response = perform(request);

        assertThat(request.isAsyncStarted(), is(false));
        assertThat(response.getContentAsString(), is(LnurlAuthSessionEventsFilter.AUTHENTICATED_EVENT));
        assertThat(broker.subscriberCount(), is(0));
    }

    @Test
    void itShouldCompleteAndUnsubscribeOnTimeout() throws Exception {
        MockHttpServletRequest request = eventsRequest(randomK1());
        perform(request);
        assertThat(broker.subscriberCount(), is(1));

        fire(request, AsyncListener::onTimeout);

        assertThat(request.isAsyncStarted(), is(false));
        assertThat(broker.subscriberCount(), is(0));
    }

    @Test
    void itShouldUnsubscribeOnError() throws Exception {
        MockHttpServletRequest request = eventsRequest(randomK1());
        perform(request);

        fire(request, AsyncListener::onError);

        assertThat(broker.subscriberCount(), is(0));
    }

    @Test
    void itShouldSendEventIfK1IsSignedWhileStreamIsOpened() throws Exception {
        K1 k1 = randomK1();
        pairedOnSecondLookup.add(k1.toHex());

        MockHttpServletRequest request = eventsRequest(k1);
        MockHttpServletResponse response = perform(request);

        assertThat(response.getContentAsString(), is(RETRY + LnurlAuthSessionEventsFilter.AUTHENTICATED_EVENT));
        assertThat(request.isAsyncStarted(), is(false));
        assertThat(broker.subscriberCount(), is(0));
    }

    @Test
    void itShouldRespondWithNoContentIfBrokerRejectsStream() throws Exception {
        K1 k1 = randomK1();
        for (int i = 0; i < LnurlAuthSessionEventsBroker.MAX_SUBSCRIBERS_PER_K1; i++) {
            assertThat(eventsRequestStarted(k1), is(true));
        }

        MockHttpServletRequest rejected = eventsRequest(k1);
        assertThat(perform(rejected).getStatus(), is(204));
        assertThat(rejected.isAsyncStarted(), is(false));
        assertThat(broker.subscriberCount(), is(LnurlAuthSessionEventsBroker.MAX_SUBSCRIBERS_PER_K1));

        assertThat("other k1s are not affected", eventsRequestStarted(randomK1()), is(true));
    }

    @Test
    void itShouldCloseAllStreams() throws Exception {
        MockHttpServletRequest request1 = eventsRequest(randomK1());
        MockHttpServletRequest request2 = eventsRequest(randomK1());
        MockHttpServletResponse response1 = perform(request1);
        perform(request2);

        broker.closeAll();

        assertThat(request1.isAsyncStarted(), is(false));
        assertThat(request2.isAsyncStarted(), is(false));
        assertThat("no event sent", response1.getContentAsString(), is(RETRY));
        assertThat(broker.subscriberCount(), is(0));
    }

    @Test
    void itShouldReleaseStreamOnErrorFollowedByComplete() throws Exception {
        K1 k1 = randomK1();
        MockHttpServletRequest request = eventsRequest(k1);
        perform(request);

        // e.g. the container reports an error and completes the request afterwards
        fire(request, AsyncListener::onError);
        fire(request, AsyncListener::onComplete);
        broker.notifyAuthenticated(k1);

        assertThat(broker.subscriberCount(), is(0));
    }

    private boolean eventsRequestStarted(K1 k1) throws Exception {
        MockHttpServletRequest request = eventsRequest(k1);
        perform(request);
        return request.isAsyncStarted();
    }

    @Test
    void itShouldApplyTimeout() throws Exception {
        MockHttpServletRequest request = eventsRequest(randomK1());
        perform(request);

        assertThat(request.getAsyncContext().getTimeout(), is(10_000L));
    }

    @Test
    void itShouldCloseStreamIfAsyncIsNotSupported() throws Exception {
        MockHttpServletRequest request = eventsRequest(randomK1());
        request.setAsyncSupported(false);

        MockHttpServletResponse response = perform(request);

        assertThat(request.isAsyncStarted(), is(false));
        assertThat(response.getContentAsString(), is(RETRY));
        assertThat(broker.subscriberCount(), is(0));
    }
}
