package org.tbk.electrum.gateway.example.job;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.quartz.Job;
import org.quartz.JobBuilder;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.tbk.electrum.ElectrumDaemon;
import org.tbk.electrum.model.ConfigKey;

@Slf4j
@Configuration(proxyBeanMethods = false)
class LogElectrumConfigJobConfig {

    @RequiredArgsConstructor
    public static class ElectrumConfigLoggingJob implements Job {
        @NonNull
        private ElectrumDaemon client;

        @Override
        public void execute(JobExecutionContext context) {
            printConfig(ConfigKey.fee_policy_default);
            printConfig(ConfigKey.network_skipmerklecheck);
            printConfig(ConfigKey.wallet_spend_confirmed_only);
            printConfig(ConfigKey.wallet_freeze_reused_address_utxos);
            printConfig(ConfigKey.wallet_coin_chooser_output_rounding);
            printConfig(ConfigKey.log_to_file);

            printConfig(ConfigKey.network_proxy_enabled);
            // may contain credentials
            printIsConfigured(ConfigKey.network_proxy);
            printIsConfigured(ConfigKey.network_proxy_user);
        }

        private void printConfig(ConfigKey key) {
            log.info("config '{}': {}", key.getKey(), this.client.getConfig(key).orElse(null));
        }

        private void printIsConfigured(ConfigKey key) {
            log.info("config '{}' is set: {}", key.getKey(), this.client.getConfig(key).isPresent());
        }
    }

    @Bean
    ElectrumConfigLoggingJob electrumConfigLoggingJob(ElectrumDaemon electrumClient) {
        return new ElectrumConfigLoggingJob(electrumClient);
    }

    @Bean
    JobDetail electrumConfigLoggingJobDetail() {
        return JobBuilder.newJob()
                .ofType(ElectrumConfigLoggingJob.class)
                .storeDurably()
                .withIdentity("ElectrumConfigLoggingJob")
                .withDescription("Fetch and log electrum config.")
                .build();
    }
}
