package org.tbk.bitcoin.example.payreq.payment;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.tbk.bitcoin.example.payreq.bitcoin.block.BitcoinBlock;
import org.tbk.bitcoin.example.payreq.common.Network;
import org.tbk.bitcoin.example.payreq.order.Order;

import javax.sql.DataSource;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Verifies that a failure while reevaluating one payment request neither prevents
 * nor rolls back the reevaluation of the other open payment requests.
 */
@SpringJUnitConfig
class BitcoinOnchainPaymentListenerTest {

    private static final PaymentRequest.PaymentRequestId FIRST = PaymentRequest.PaymentRequestId.of("first");
    private static final PaymentRequest.PaymentRequestId FAILING = PaymentRequest.PaymentRequestId.of("failing");
    private static final PaymentRequest.PaymentRequestId LAST = PaymentRequest.PaymentRequestId.of("last");

    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement(proxyTargetClass = true)
    static class TestConfig {

        @Bean
        DataSource dataSource() {
            return new SimpleDriverDataSource(new org.sqlite.JDBC(), "jdbc:sqlite::memory:");
        }

        @Bean
        PlatformTransactionManager transactionManager(DataSource dataSource) {
            return new DataSourceTransactionManager(dataSource);
        }

        @Bean
        BitcoinOnchainPaymentRequests bitcoinOnchainPaymentRequests() {
            BitcoinOnchainPaymentRequests repository = mock(BitcoinOnchainPaymentRequests.class);
            when(repository.findIdsByStatus(PaymentRequest.Status.PAYMENT_EXPECTED))
                    .thenReturn(List.of(FIRST, FAILING, LAST));
            return repository;
        }

        @Bean
        RecordingPaymentRequestService paymentRequestService() {
            return new RecordingPaymentRequestService();
        }

        @Bean
        BitcoinOnchainPaymentListener bitcoinOnchainPaymentListener(RecordingPaymentRequestService paymentRequestService,
                                                                    BitcoinOnchainPaymentRequests bitcoinOnchainPaymentRequests) {
            return new BitcoinOnchainPaymentListener(paymentRequestService, bitcoinOnchainPaymentRequests);
        }
    }

    @Transactional
    static class RecordingPaymentRequestService implements PaymentRequestService {
        private final List<PaymentRequest.PaymentRequestId> committed = new CopyOnWriteArrayList<>();

        List<PaymentRequest.PaymentRequestId> committed() {
            return List.copyOf(committed);
        }

        @Override
        public PaymentRequest reevaluatePaymentRequestById(PaymentRequest.PaymentRequestId paymentRequestId) {
            if (FAILING.equals(paymentRequestId)) {
                throw new IllegalStateException("Simulated error while reevaluating payment request");
            }
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    committed.add(paymentRequestId);
                }
            });
            return null;
        }

        @Override
        public PaymentRequest createOnchainPayment(Order order, Network network, Instant validUntil, int minConfirmations) {
            throw new UnsupportedOperationException();
        }

        @Override
        public PaymentRequest createLightningPayment(Order order, Network network, Instant validUntil) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<PaymentRequest> findPaymentRequestFor(Order order) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<PaymentRequest> findPaymentRequestBy(PaymentRequest.PaymentRequestId paymentRequestId) {
            throw new UnsupportedOperationException();
        }
    }

    @Autowired
    private BitcoinOnchainPaymentListener sut;

    @Autowired
    private RecordingPaymentRequestService paymentRequestService;

    @Test
    void itShouldCommitReevaluationsIndependently() {
        sut.onBlockCreatedEvent(BitcoinBlock.BitcoinBlockCreatedEvent.of(BitcoinBlock.BitcoinBlockId.create()));

        assertThat(paymentRequestService.committed(), contains(FIRST, LAST));
    }
}
