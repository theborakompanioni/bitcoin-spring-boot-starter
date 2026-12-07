package org.tbk.bitcoin.example.payreq.payment;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.tbk.bitcoin.example.payreq.bitcoin.block.BitcoinBlock;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
class BitcoinOnchainPaymentListener {

    @NonNull
    private final PaymentRequestService paymentRequestService;

    @NonNull
    private final BitcoinOnchainPaymentRequests bitcoinOnchainPaymentRequests;

    /**
     * Reevaluates all open onchain payment requests when a new block arrives.
     *
     * <p>Intentionally not wrapped in a surrounding transaction: Every payment request is
     * reevaluated in its own transaction, so that a failure does not roll back the others and
     * the (single) database connection is not held while waiting for the bitcoin api.
     */
    @Async
    @TransactionalEventListener
    void onBlockCreatedEvent(BitcoinBlock.BitcoinBlockCreatedEvent event) {
        List<PaymentRequest.PaymentRequestId> paymentRequestIds = bitcoinOnchainPaymentRequests
                .findIdsByStatus(PaymentRequest.Status.PAYMENT_EXPECTED);

        log.info("Found {} onchain payment requests waiting to be paid", paymentRequestIds.size());

        for (PaymentRequest.PaymentRequestId paymentRequestId : paymentRequestIds) {
            try {
                paymentRequestService.reevaluatePaymentRequestById(paymentRequestId);
            } catch (Exception e) {
                log.error("Error while reevaluating payment request in loop - continue with next item", e);
            }
        }
    }
}
