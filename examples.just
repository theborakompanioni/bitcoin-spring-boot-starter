# This justfile requires https://github.com/casey/just


# run payment request example application
[group("examples")]
bitcoin-payment-request:
    @./gradlew -p examples/incubator/bitcoin-payment-request-example-application bootRun --args="--spring.profiles.active=development"

# run spring lnurl auth example application
[group("examples")]
spring-lnurl-auth:
    @./gradlew -p incubator/spring-lnurl/spring-lnurl-auth-example-application bootRun --args="--spring.profiles.active=development"

# run spring lnurl auth example application on localhost without tor - log in with `just spring-lnurl-auth-sign`
[group("examples")]
spring-lnurl-auth-local:
    @./gradlew -p incubator/spring-lnurl/spring-lnurl-auth-example-application bootRun --args="--spring.profiles.active=development --org.tbk.tor.enabled=false --app.lnurl-auth-base-url=http://localhost:8080"

# sign the lnurl shown on http://localhost:8080/login like a wallet (same wallet name, same user)
[group("examples")]
spring-lnurl-auth-sign lnurl wallet="dev":
    @./gradlew -q -p incubator/spring-lnurl/spring-lnurl-auth-example-application devWallet --args="{{lnurl}} {{wallet}}"

# run electrum gateway example application
[group("examples")]
electrum-gateway:
    @./gradlew -p examples/incubator/bitcoin-electrum-gateway-example-application bootRun --args='--spring.profiles.active=development'

# run electrum shell example application
[group("examples")]
electrum-shell:
    @SPRING_PROFILES_ACTIVE=mainnet \
    ./gradlew \
    --no-daemon \
    --console=plain \
    -p examples/incubator/bitcoin-electrum-shell-example-application \
    bootRun

# run exchange rate example application
[group("examples")]
bitcoin-exchange-rate:
    @./gradlew -p examples/bitcoin-exchange-rate-example-application bootRun --args="--spring.profiles.active=development"
