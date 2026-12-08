package org.tbk.bitcoin.example.payreq.payment;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import org.bitcoinj.base.Address;
import org.consensusj.bitcoin.jsonrpc.BitcoinClient;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.tbk.bitcoin.example.payreq.common.Currencies;
import org.tbk.bitcoin.example.payreq.common.Network;
import org.tbk.bitcoin.example.payreq.order.LineItem;
import org.tbk.bitcoin.example.payreq.order.Order;
import org.tbk.bitcoin.example.payreq.order.OrderService;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;

/**
 * Verifies with the real persistence setup (JPA, Hikari, SQLite with a single connection) that neither
 * a transaction, nor an entity manager, nor a database connection is held while a payment request
 * is reevaluated against the bitcoin node.
 */
@SpringBootTest
@ActiveProfiles("test")
class PaymentRequestServiceConnectionTest {

    @MockitoSpyBean
    private BitcoinClient bitcoinClient;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private OrderService orderService;

    @Autowired
    private PaymentRequestService sut;

    @Test
    void itShouldNotHoldDatabaseConnectionDuringRemoteCall() throws Exception {
        HikariDataSource hikariDataSource = dataSource.unwrap(HikariDataSource.class);
        assertThat(hikariDataSource.getMaximumPoolSize(), is(1));

        Order order = orderService.createOrder(List.of(new LineItem("test", Money.of(new BigDecimal("0.0001"), Currencies.BTC))), "");
        PaymentRequest paymentRequest = sut.createOnchainPayment(order, Network.regtest, Instant.now().plus(5, ChronoUnit.MINUTES), 0);

        // other threads (e.g. scheduled jobs, async event listeners) may use the database concurrently -
        // hence, only inspect what is bound to the calling thread.
        Thread testThread = Thread.currentThread();
        AtomicReference<Boolean> resourcesBoundDuringRemoteCall = new AtomicReference<>();
        doAnswer(invocation -> {
            if (Thread.currentThread() == testThread) {
                resourcesBoundDuringRemoteCall.set(TransactionSynchronizationManager.isActualTransactionActive()
                        || TransactionSynchronizationManager.hasResource(entityManagerFactory)
                        || TransactionSynchronizationManager.hasResource(dataSource)
                        || TransactionSynchronizationManager.hasResource(hikariDataSource));
            }
            return invocation.callRealMethod();
        }).when(bitcoinClient).getReceivedByAddress(any(Address.class), anyInt());

        PaymentRequest result = sut.reevaluatePaymentRequestById(paymentRequest.getId());

        assertThat(result.isOpen(), is(true));
        assertThat("remote call has been invoked on calling thread", resourcesBoundDuringRemoteCall.get(), is(notNullValue()));
        assertThat("no transaction, entity manager or connection bound during remote call", resourcesBoundDuringRemoteCall.get(), is(false));
    }
}
