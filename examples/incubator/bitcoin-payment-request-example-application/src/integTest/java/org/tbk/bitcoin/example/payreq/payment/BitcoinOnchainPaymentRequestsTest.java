package org.tbk.bitcoin.example.payreq.payment;

import org.javamoney.moneta.Money;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.tbk.bitcoin.example.payreq.common.Currencies;
import org.tbk.bitcoin.example.payreq.common.Network;
import org.tbk.bitcoin.example.payreq.order.LineItem;
import org.tbk.bitcoin.example.payreq.order.Order;
import org.tbk.bitcoin.example.payreq.order.OrderService;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.*;

@SpringBootTest
@ActiveProfiles("test")
class BitcoinOnchainPaymentRequestsTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private PaymentRequestService paymentRequestService;

    @Autowired
    private BitcoinOnchainPaymentRequests sut;

    @Test
    void itShouldFindIdsByStatus() {
        Order order = orderService.createOrder(List.of(new LineItem("test", Money.of(new BigDecimal("0.0001"), Currencies.BTC))), "");
        Instant validUntil = Instant.now().plus(5, ChronoUnit.MINUTES);
        PaymentRequest paymentRequest = paymentRequestService.createOnchainPayment(order, Network.regtest, validUntil, 0);

        List<PaymentRequest.PaymentRequestId> openIds = sut.findIdsByStatus(PaymentRequest.Status.PAYMENT_EXPECTED);
        assertThat(openIds, hasItem(paymentRequest.getId()));

        List<PaymentRequest.PaymentRequestId> completedIds = sut.findIdsByStatus(PaymentRequest.Status.COMPLETED);
        assertThat(completedIds, not(hasItem(paymentRequest.getId())));
    }
}
