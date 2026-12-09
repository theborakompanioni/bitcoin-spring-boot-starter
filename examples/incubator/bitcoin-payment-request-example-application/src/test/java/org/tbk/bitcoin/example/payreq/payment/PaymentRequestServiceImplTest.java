package org.tbk.bitcoin.example.payreq.payment;

import org.bitcoinj.base.Address;
import org.bitcoinj.base.BitcoinNetwork;
import org.bitcoinj.base.Coin;
import org.bitcoinj.base.ScriptType;
import org.bitcoinj.crypto.ECKey;
import org.bitcoinj.params.RegTestParams;
import org.consensusj.bitcoin.jsonrpc.BitcoinClient;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lightningj.lnd.wrapper.SynchronousLndAPI;
import org.lightningj.lnd.wrapper.message.AddInvoiceResponse;
import org.lightningj.lnd.wrapper.message.Invoice;
import org.mockito.ArgumentCaptor;
import org.lightningj.lnd.wrapper.message.PaymentHash;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.tbk.bitcoin.example.payreq.common.Network;
import org.tbk.bitcoin.example.payreq.lnd.CachedLndInfos;
import org.tbk.bitcoin.example.payreq.order.Order;

import javax.sql.DataSource;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.sameInstance;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/**
 * Verifies that payment requests are reevaluated without holding a database transaction
 * (and therefore the single database connection) while waiting on a remote node.
 */
@SpringJUnitConfig
class PaymentRequestServiceImplTest {

    private static final Address ADDRESS = new ECKey().toAddress(ScriptType.P2WPKH, BitcoinNetwork.REGTEST);

    @Configuration(proxyBeanMethods = false)
    @EnableTransactionManagement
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
        BitcoinClient bitcoinClient() {
            return mock(BitcoinClient.class);
        }

        @Bean
        SynchronousLndAPI lndApi() {
            return mock(SynchronousLndAPI.class);
        }

        @Bean
        PaymentRequests paymentRequests() {
            return mock(PaymentRequests.class);
        }

        @Bean
        CachedLndInfos cachedLndInfos() {
            return mock(CachedLndInfos.class);
        }

        @Bean
        PaymentRequestService paymentRequestService(BitcoinClient bitcoinClient,
                                                    SynchronousLndAPI lndApi,
                                                    PaymentRequests paymentRequests,
                                                    CachedLndInfos cachedLndInfos,
                                                    PlatformTransactionManager transactionManager) {
            return new PaymentRequestServiceImpl(bitcoinClient,
                    lndApi,
                    paymentRequests,
                    cachedLndInfos,
                    transactionManager);
        }
    }

    @Autowired
    private PaymentRequestService sut;

    @Autowired
    private BitcoinClient bitcoinClient;

    @Autowired
    private SynchronousLndAPI lndApi;

    @Autowired
    private PaymentRequests paymentRequests;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private CachedLndInfos cachedLndInfos;

    @BeforeEach
    void setUp() {
        reset(bitcoinClient, lndApi, paymentRequests, cachedLndInfos);
        when(paymentRequests.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void itShouldCreateLightningInvoiceWithAmountInSatoshis() throws Exception {
        when(cachedLndInfos.supportsNetwork(any())).thenReturn(true);
        when(lndApi.addInvoice(any(Invoice.class))).thenReturn(new AddInvoiceResponse());

        sut.createLightningPayment(mockOrder(), Network.regtest, Instant.now().plus(Duration.ofHours(1)));

        ArgumentCaptor<Invoice> invoiceCaptor = ArgumentCaptor.forClass(Invoice.class);
        verify(lndApi).addInvoice(invoiceCaptor.capture());

        // price of the mocked order is 0.001 BTC
        assertThat(invoiceCaptor.getValue().getValue(), is(100_000L));
    }

    @Test
    void itShouldCreateOnchainPaymentUrlWithAmountInBitcoin() {
        assertThat(newOnchainPaymentRequest().getPaymentUrl(), is("bitcoin:%s?amount=0.001".formatted(ADDRESS)));
    }

    @Test
    void itShouldNotHoldTransactionDuringRemoteCall() throws Exception {
        BitcoinOnchainPaymentRequest paymentRequest = newOnchainPaymentRequest();
        when(paymentRequests.findById(paymentRequest.getId())).thenReturn(Optional.of(paymentRequest));

        AtomicReference<Boolean> transactionActiveDuringRemoteCall = new AtomicReference<>();
        when(bitcoinClient.getReceivedByAddress(any(Address.class), anyInt())).thenAnswer(invocation -> {
            transactionActiveDuringRemoteCall.set(TransactionSynchronizationManager.isActualTransactionActive());
            return Coin.COIN;
        });

        AtomicReference<Boolean> transactionActiveDuringSave = new AtomicReference<>();
        when(paymentRequests.save(any())).thenAnswer(invocation -> {
            transactionActiveDuringSave.set(TransactionSynchronizationManager.isActualTransactionActive());
            return invocation.getArgument(0);
        });

        PaymentRequest result = sut.reevaluatePaymentRequestById(paymentRequest.getId());

        assertThat(result.isCompleted(), is(true));
        assertThat(transactionActiveDuringRemoteCall.get(), is(false));
        assertThat(transactionActiveDuringSave.get(), is(true));
    }

    @Test
    void itShouldParticipateInExistingTransaction() throws Exception {
        BitcoinOnchainPaymentRequest paymentRequest = newOnchainPaymentRequest();
        when(paymentRequests.findById(paymentRequest.getId())).thenReturn(Optional.of(paymentRequest));

        AtomicReference<Boolean> transactionActiveDuringRemoteCall = new AtomicReference<>();
        when(bitcoinClient.getReceivedByAddress(any(Address.class), anyInt())).thenAnswer(invocation -> {
            transactionActiveDuringRemoteCall.set(TransactionSynchronizationManager.isActualTransactionActive());
            return Coin.ZERO;
        });

        PaymentRequest result = new TransactionTemplate(transactionManager)
                .execute(status -> sut.reevaluatePaymentRequestById(paymentRequest.getId()));

        assertThat(result.isOpen(), is(true));
        assertThat(transactionActiveDuringRemoteCall.get(), is(true));
    }

    @Test
    void itShouldNotUpdatePaymentRequestThatBecameFinalInTheMeantime() throws Exception {
        BitcoinOnchainPaymentRequest snapshot = newOnchainPaymentRequest();
        BitcoinOnchainPaymentRequest current = newOnchainPaymentRequest();
        current.markExpired();

        when(paymentRequests.findById(snapshot.getId()))
                .thenReturn(Optional.of(snapshot))
                .thenReturn(Optional.of(current));
        when(bitcoinClient.getReceivedByAddress(any(Address.class), anyInt())).thenReturn(Coin.COIN);

        PaymentRequest result = sut.reevaluatePaymentRequestById(snapshot.getId());

        assertThat(result, is(sameInstance(current)));
        assertThat(result.getStatus(), is(PaymentRequest.Status.EXPIRED));
        verify(paymentRequests, never()).save(any());
    }

    @Test
    void itShouldNotCallRemoteNodeForFinalPaymentRequest() {
        BitcoinOnchainPaymentRequest paymentRequest = newOnchainPaymentRequest();
        paymentRequest.markCompleted();
        when(paymentRequests.findById(paymentRequest.getId())).thenReturn(Optional.of(paymentRequest));

        PaymentRequest result = sut.reevaluatePaymentRequestById(paymentRequest.getId());

        assertThat(result.isCompleted(), is(true));
        verifyNoInteractions(bitcoinClient);
        verify(paymentRequests, never()).save(any());
    }

    @Test
    void itShouldMarkExpiredPaymentRequestWithoutRemoteCall() {
        Order order = mockOrder();
        BitcoinOnchainPaymentRequest paymentRequest = new BitcoinOnchainPaymentRequest(order, Instant.now().minusSeconds(1), ADDRESS, 0);
        when(paymentRequests.findById(paymentRequest.getId())).thenReturn(Optional.of(paymentRequest));

        PaymentRequest result = sut.reevaluatePaymentRequestById(paymentRequest.getId());

        assertThat(result.getStatus(), is(PaymentRequest.Status.EXPIRED));
        verifyNoInteractions(bitcoinClient);
        verify(paymentRequests).save(paymentRequest);
    }

    @Test
    void itShouldCompleteFullyPaidLightningPaymentRequest() throws Exception {
        assertThat(reevaluateLightningPaymentRequest(settledInvoice(100_000L)).getStatus(), is(PaymentRequest.Status.COMPLETED));
    }

    @Test
    void itShouldNotCompleteUnderpaidLightningPaymentRequest() throws Exception {
        assertThat(reevaluateLightningPaymentRequest(settledInvoice(99_999L)).getStatus(), is(PaymentRequest.Status.PAYMENT_EXPECTED));
    }

    @Test
    void itShouldExpireLightningPaymentRequestOfExpiredInvoice() throws Exception {
        // created 2 hours ago with a lifetime of 1 hour
        Invoice invoice = openInvoice(Instant.now().minus(Duration.ofHours(2)), Duration.ofHours(1));

        assertThat(reevaluateLightningPaymentRequest(invoice).getStatus(), is(PaymentRequest.Status.EXPIRED));
    }

    @Test
    void itShouldExpireLightningPaymentRequestOfCanceledInvoice() throws Exception {
        Invoice invoice = openInvoice(Instant.now(), Duration.ofHours(1));
        invoice.setState(Invoice.InvoiceState.CANCELED);

        assertThat(reevaluateLightningPaymentRequest(invoice).getStatus(), is(PaymentRequest.Status.EXPIRED));
    }

    @Test
    void itShouldKeepLightningPaymentRequestOfOpenInvoice() throws Exception {
        // created 2 hours ago with a lifetime of 1 day (lnd default) - expiry is not the remaining time
        Invoice invoice = openInvoice(Instant.now().minus(Duration.ofHours(2)), Duration.ofDays(1));

        assertThat(reevaluateLightningPaymentRequest(invoice).getStatus(), is(PaymentRequest.Status.PAYMENT_EXPECTED));
    }

    private static Invoice openInvoice(Instant creationDate, Duration expiry) {
        Invoice invoice = new Invoice();
        invoice.setSettled(false);
        invoice.setState(Invoice.InvoiceState.OPEN);
        invoice.setCreationDate(creationDate.getEpochSecond());
        invoice.setExpiry(expiry.toSeconds());
        return invoice;
    }

    private PaymentRequest reevaluateLightningPaymentRequest(Invoice invoice) throws Exception {
        // price of the mocked order is 0.001 BTC (100_000 sat)
        LndInvoicePaymentRequest paymentRequest = new LndInvoicePaymentRequest(mockOrder(), Instant.now().plus(Duration.ofHours(1)),
                RegTestParams.get(), "lnbcrt1test", new byte[32]);
        when(paymentRequests.findById(paymentRequest.getId())).thenReturn(Optional.of(paymentRequest));
        when(lndApi.lookupInvoice(any(PaymentHash.class))).thenReturn(invoice);

        return sut.reevaluatePaymentRequestById(paymentRequest.getId());
    }

    private static Invoice settledInvoice(long amountPaidSat) {
        Invoice invoice = new Invoice();
        invoice.setSettled(true);
        invoice.setAmtPaidSat(amountPaidSat);
        return invoice;
    }

    private static BitcoinOnchainPaymentRequest newOnchainPaymentRequest() {
        return new BitcoinOnchainPaymentRequest(mockOrder(), Instant.now().plus(Duration.ofHours(1)), ADDRESS, 0);
    }

    private static Order mockOrder() {
        Order order = mock(Order.class);
        when(order.getId()).thenReturn(Order.OrderId.create());
        when(order.getPrice()).thenReturn(Money.of(0.001, "BTC"));
        when(order.getDisplayPrice()).thenReturn("0.001 BTC");
        return order;
    }
}
