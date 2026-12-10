🗲 spring-lnurl
===

Spring Security Authentication with `lnurl-auth`.

- provides a default `lnurl-auth` login page
- provides basic in-memory setup for easy integration
- extensible with your own custom handling if needed

### Usage
Add `LnurlAuthConfigurer` to your `SecurityFilterChain`. It handles these endpoints (`GET` only, matched by path):

- the **wallet endpoint** (default `/lnurl-auth/wallet/login`): called by a wallet with the signed challenge
  (`k1`, `sig` and `key`). The wallet is paired with the challenge via your `LnurlAuthUserPairingService`.
- the **session endpoint** (default `/lnurl-auth/session/migrate`): called by the browser that displayed the challenge.
  It logs the user in once a wallet has signed the challenge whose `k1` is stored in the browser's session.
- the **session events endpoint** (default `/lnurl-auth/session/events`): an optional
  [Server-Sent Events](https://developer.mozilla.org/en-US/docs/Web/API/Server-sent_events) stream that notifies
  the browser as soon as a wallet has signed its challenge - so it can call the session endpoint right away.

#### Default login page
```java
http.with(LnurlAuthConfigurer.create(k1Manager, pairingService), lnurlAuth -> lnurlAuth
        .loginPageEndpoint(loginPage -> loginPage
                .lnurlAuthFactory(lnurlAuthFactory) // enables the page
                .baseUri("/login") // default: /lnurl-auth/login
                // initial delay, interval, max attempts - these are the defaults
                .pollingOptions(new LoginPagePollingOptions(Duration.ofSeconds(3), Duration.ofSeconds(3), 100))
        )
        .sessionEndpoint(session -> session
                .successHandlerCustomizer(handler -> handler.setDefaultTargetUrl("/home"))
        )
);
```
All base uris are plain paths, matched like form login with the `PathPatternRequestMatcher.Builder` shared by
`HttpSecurity` - the page links follow its base path. The callback url of the `LnurlAuthFactory` must point to the
wallet endpoint.
The login is saved with the application's `SecurityContextRepository`, so it needs a session.
The page shows a new challenge as QR code and calls the session endpoint once a wallet signed it. On `?error` it shows the message of `WebAttributes.AUTHENTICATION_EXCEPTION`, on `?logout` a notice.
To redirect unauthenticated requests to the page, configure an entry point, e.g.
`exceptionHandling(it -> it.authenticationEntryPoint(new LoginUrlAuthenticationEntryPoint("/login")))`.

#### Your own login page
Your login page must:

1. create a challenge with `LnurlAuthFactory#createLnUrlAuth()` and store its `k1` with the configured
   `LnurlAuthK1Repository` (default: `new HttpSessionLnurlAuthK1Repository()`, change it with `lnurlAuth.k1Repository(..)`)
2. display the lnurl (`LnurlAuth#toLnurl()`), e.g. as QR code or `lightning:` link
3. call the session endpoint with `GET` from the same browser session until it succeeds:
   - if `application/json` is the preferred media type of the `Accept` header, it responds with `200 OK` and
     `{"status": "OK", "headers": {"location": "<target url>"}}`, otherwise it redirects (`302`) to the target url
   - target urls of another origin are replaced by `/`
   - it responds with `401 Unauthorized` until a wallet signed the challenge

To call the session endpoint right away, also listen to the session events endpoint:
```javascript
const events = new EventSource('/lnurl-auth/session/events');
events.addEventListener('authenticated', () => {
    events.close();
    // call the session endpoint now - make sure a poll is not running at the same time
});
```

#### Session events
The events endpoint responds with `204 No Content` if the session contains no challenge. Otherwise, it sends the
event `authenticated` once a wallet signed the challenge, or closes the stream after a timeout.
```java
lnurlAuth.sessionEventsEndpoint(events -> events
        .timeout(Duration.ofSeconds(30)) // default
        .maxStreams(1000)                // default
        // .disable() - the default login page then only polls
);
```
- **Polling stays necessary**: an instance only sees the wallet requests it handles itself.
- **Limits**: at most `maxStreams` streams in total and 3 per challenge - further requests get `204 No Content`.

#### Wallet response
The wallet endpoint responds with `{"status": "OK"}` or `401` and `{"status": "ERROR", "reason": "..."}`, written by
the success and failure handler of `LnurlAuthWalletAuthenticationFilter`. To change the response, replace them:
```java
lnurlAuth.withObjectPostProcessor(new ObjectPostProcessor<LnurlAuthWalletAuthenticationFilter>() {
    @Override
    public <O extends LnurlAuthWalletAuthenticationFilter> O postProcess(O filter) {
        filter.setAuthenticationSuccessHandler(mySuccessHandler);
        return filter;
    }
});
```
To react to wallet logins, listen for `LnurlAuthWalletActionEvent`.
To reject a wallet, throw from `LnurlAuthUserPairingService#pairUserWithK1` or return a locked, disabled or expired user.
Event listeners cannot stop a login.

### Examples
See the [Spring Security Authentication with lnurl-auth example application](https://github.com/theborakompanioni/bitcoin-spring-boot-starter/tree/master/incubator/spring-lnurl/spring-lnurl-auth-example-application).

<p align="center">
    <img src="https://github.com/theborakompanioni/bitcoin-spring-boot-starter/raw/master/incubator/spring-lnurl/docs/assets/images/screenshot.png" alt="Screenshot" />
</p>

# Resources
- lnurl RFC (GitHub): https://github.com/fiatjaf/lnurl-rfc
- Wallets supporting lnurl: https://github.com/fiatjaf/awesome-lnurl#wallets
- Spring Security (GitHub): https://github.com/spring-projects/spring-security
- Spring Security Reference: https://docs.spring.io/spring-security/site/docs/current/reference/htmlsingle/


