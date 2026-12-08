package org.tbk.bitcoin.example.payreq.payment;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import org.consensusj.bitcoin.jsonrpc.BitcoinClient;
import org.javamoney.moneta.Money;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.ActiveProfiles;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

/**
 * Verifies with the real persistence setup (JPA, Hikari, SQLite with a single connection) that neither
 * a transaction, nor an entity manager, nor a database connection is held while a payment request
 * is reevaluated against the bitcoin node.
 */
@SpringBootTest
@ActiveProfiles("test")
class PaymentRequestServiceConnectionTest {

    // the thread whose calls to `getReceivedByAddress` are inspected - other threads (e.g. scheduled jobs,
    // async event listeners) may use the client and the database concurrently.
    private static final AtomicReference<Thread> INSPECTED_THREAD = new AtomicReference<>();

    private static final AtomicReference<Boolean> RESOURCES_BOUND_DURING_REMOTE_CALL = new AtomicReference<>();

    /**
     * Wraps the {@link BitcoinClient} once on context creation (instead of stubbing it at runtime, which
     * is not safe while other threads use it) and records what is bound to the inspected thread.
     */
    @TestConfiguration(proxyBeanMethods = false)
    static class InspectingBitcoinClientConfig {

        @Bean
        static BeanPostProcessor inspectingBitcoinClientPostProcessor(ObjectProvider<EntityManagerFactory> entityManagerFactory,
                                                                      ObjectProvider<DataSource> dataSource) {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (!(bean instanceof BitcoinClient client)) {
                        return bean;
                    }
                    return mock(client.getClass(), withSettings()
                            .spiedInstance(client)
                            .defaultAnswer(invocation -> {
                                boolean inspected = "getReceivedByAddress".equals(invocation.getMethod().getName())
                                        && Thread.currentThread() == INSPECTED_THREAD.get();
                                if (inspected) {
                                    DataSource ds = dataSource.getObject();
                                    RESOURCES_BOUND_DURING_REMOTE_CALL.set(TransactionSynchronizationManager.isActualTransactionActive()
                                            || TransactionSynchronizationManager.hasResource(entityManagerFactory.getObject())
                                            || TransactionSynchronizationManager.hasResource(ds)
                                            || TransactionSynchronizationManager.hasResource(ds.unwrap(HikariDataSource.class)));
                                }
                                return invocation.callRealMethod();
                            }));
                }
            };
        }
    }

    @Autowired
    private DataSource dataSource;

    @Autowired
    private OrderService orderService;

    @Autowired
    private PaymentRequestService sut;

    @Test
    void itShouldNeverRetireTheConnectionToTheInMemoryDatabase() throws Exception {
        // an in-memory database lives only as long as its connection - a retired connection
        // would be replaced with one to a new, empty database.
        HikariDataSource hikariDataSource = dataSource.unwrap(HikariDataSource.class);
        assertThat(hikariDataSource.getJdbcUrl(), is("jdbc:sqlite::memory:"));
        assertThat(hikariDataSource.getMaxLifetime(), is(0L));
    }

    @Test
    void itShouldNotHoldDatabaseConnectionDuringRemoteCall() throws Exception {
        HikariDataSource hikariDataSource = dataSource.unwrap(HikariDataSource.class);
        assertThat(hikariDataSource.getMaximumPoolSize(), is(1));

        Order order = orderService.createOrder(List.of(new LineItem("test", Money.of(new BigDecimal("0.0001"), Currencies.BTC))), "");
        PaymentRequest paymentRequest = sut.createOnchainPayment(order, Network.regtest, Instant.now().plus(5, ChronoUnit.MINUTES), 0);

        INSPECTED_THREAD.set(Thread.currentThread());
        RESOURCES_BOUND_DURING_REMOTE_CALL.set(null);

        PaymentRequest result;
        try {
            result = sut.reevaluatePaymentRequestById(paymentRequest.getId());
        } finally {
            INSPECTED_THREAD.set(null);
        }

        assertThat(result.isOpen(), is(true));
        assertThat("remote call has been invoked on calling thread", RESOURCES_BOUND_DURING_REMOTE_CALL.get(), is(notNullValue()));
        assertThat("no transaction, entity manager or connection bound during remote call", RESOURCES_BOUND_DURING_REMOTE_CALL.get(), is(false));
    }
}
