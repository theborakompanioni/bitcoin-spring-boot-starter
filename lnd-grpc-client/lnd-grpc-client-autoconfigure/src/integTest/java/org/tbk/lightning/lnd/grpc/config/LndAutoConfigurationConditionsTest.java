package org.tbk.lightning.lnd.grpc.config;

import org.junit.jupiter.api.Test;
import org.lightningj.lnd.wrapper.SynchronousLndAPI;
import org.lightningj.lnd.wrapper.message.GetInfoResponse;
import org.lightningj.lnd.wrapper.message.NetworkInfo;
import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LndAutoConfigurationConditionsTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    LndMetricsAutoConfiguration.class,
                    LndHealthContributorAutoConfiguration.class
            ));

    @Configuration(proxyBeanMethods = false)
    static class SingleApiConfig {
        @Bean
        SynchronousLndAPI lndApi() throws Exception {
            SynchronousLndAPI api = mock(SynchronousLndAPI.class);
            when(api.getInfo()).thenReturn(new GetInfoResponse());
            when(api.getNetworkInfo()).thenReturn(new NetworkInfo());
            return api;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class FailingApiConfig {
        @Bean
        SynchronousLndAPI lndApi() throws Exception {
            SynchronousLndAPI api = mock(SynchronousLndAPI.class);
            // an exception without message
            when(api.getInfo()).thenThrow(new IllegalStateException());
            return api;
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class MultipleApisConfig {
        @Bean
        SynchronousLndAPI lndApi0() {
            return mock(SynchronousLndAPI.class);
        }

        @Bean
        SynchronousLndAPI lndApi1() {
            return mock(SynchronousLndAPI.class);
        }
    }

    @Test
    void itShouldStartWithMultipleApis() {
        this.contextRunner.withUserConfiguration(MultipleApisConfig.class)
                .run(context -> {
                    assertThat(context.getStartupFailure(), is(nullValue()));
                    assertThat(context.getBeansOfType(LndMetricsAutoConfiguration.LndClientMetrics.class).values(), is(empty()));
                    assertThat(context.containsBean("lndApiHealthContributor"), is(true));
                });
    }

    @Test
    void itShouldUseSameInfoKeyOnSuccess() {
        this.contextRunner.withUserConfiguration(SingleApiConfig.class)
                .run(context -> {
                    assertThat(context.getStartupFailure(), is(nullValue()));
                    assertThat(context.getBeansOfType(LndMetricsAutoConfiguration.LndClientMetrics.class).values(), hasSize(1));

                    InfoContributor infoContributor = context.getBean("lndApiInfoContributor", InfoContributor.class);
                    Info.Builder builder = new Info.Builder();
                    infoContributor.contribute(builder);

                    Info info = builder.build();
                    // the error path uses "lndApi" as well - see LndInfoContributorIntegrationTest
                    assertThat(info.getDetails().keySet(), contains("lndApi"));
                    assertThat(info.get("lndApi").toString(), containsString("networkInfo"));
                });
    }

    @Test
    void itShouldContributeInfoOnExceptionWithoutMessage() {
        this.contextRunner.withUserConfiguration(FailingApiConfig.class)
                .run(context -> {
                    InfoContributor infoContributor = context.getBean("lndApiInfoContributor", InfoContributor.class);
                    Info.Builder builder = new Info.Builder();
                    infoContributor.contribute(builder);

                    assertThat(builder.build().get("lndApi").toString(), containsString("error=<empty>"));
                });
    }
}
