package org.tbk.bitcoin.example.payreq.payment;

import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityNotFoundException;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bitcoinj.base.Address;
import org.bitcoinj.base.Coin;
import org.consensusj.bitcoin.jsonrpc.BitcoinClient;
import org.javamoney.moneta.Money;
import org.jmolecules.ddd.annotation.Service;
import org.lightningj.lnd.proto.LightningApi;
import org.lightningj.lnd.wrapper.StatusException;
import org.lightningj.lnd.wrapper.SynchronousLndAPI;
import org.lightningj.lnd.wrapper.ValidationException;
import org.lightningj.lnd.wrapper.message.*;
import org.springframework.security.crypto.codec.Hex;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.tbk.bitcoin.example.payreq.common.Network;
import org.tbk.bitcoin.example.payreq.common.Satoshis;
import org.tbk.bitcoin.example.payreq.lnd.CachedLndInfos;
import org.tbk.bitcoin.example.payreq.order.Order;

import javax.money.CurrencyUnit;
import javax.money.Monetary;
import javax.money.MonetaryAmount;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class PaymentRequestServiceImpl implements PaymentRequestService {
    private static final CurrencyUnit bitcoin = Monetary.getCurrency("BTC");

    @NonNull
    private final BitcoinClient bitcoinClient;

    @NonNull
    private final SynchronousLndAPI lndApi;

    @NonNull
    private final PaymentRequests paymentRequests;

    @NonNull
    private final CachedLndInfos lndInfos;

    @NonNull
    private final PlatformTransactionManager transactionManager;

    private TransactionTemplate transactionTemplate;

    private TransactionTemplate readOnlyTransactionTemplate;

    @PostConstruct
    void init() {
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.readOnlyTransactionTemplate = new TransactionTemplate(transactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
    }

    @Override
    public PaymentRequest createOnchainPayment(Order order, Network network, Instant validUntil, int minConfirmations) {
        boolean networkSupported = bitcoinClient.getNetwork().equals(network.toNetworkParameters().network());
        if (!networkSupported) {
            throw new IllegalArgumentException("Network not supported");
        }

        Address newAddress = null;
        try {
            newAddress = bitcoinClient.getNewAddress();
        } catch (IOException e) {
            throw new RuntimeException("Error while executing 'getnewaddress' via bitcoin api", e);
        }

        BitcoinOnchainPaymentRequest paymentRequest = new BitcoinOnchainPaymentRequest(order, validUntil, newAddress, minConfirmations);

        return paymentRequests.save(paymentRequest);
    }

    @Override
    public PaymentRequest createLightningPayment(Order order, Network network, Instant validUntil) {
        if (!lndInfos.supportsNetwork(network)) {
            throw new IllegalArgumentException("Network not supported");
        }

        Instant now = Instant.now();

        AddInvoiceResponse response;
        try {
            long satoshi = Satoshis.fromBitcoin(order.getPrice());
            LightningApi.Invoice invoice = LightningApi.Invoice.newBuilder()
                    .setCreationDate(now.getEpochSecond())
                    .setExpiry(Duration.between(now, validUntil).toSeconds())
                    .setValue(satoshi)
                    .setMemo(order.getComment().orElse(""))
                    .build();
            Invoice request = new Invoice(invoice);
            response = lndApi.addInvoice(request);
        } catch (StatusException | ValidationException e) {
            throw new RuntimeException("Error while creating invoice via lnd api", e);
        }

        LndInvoicePaymentRequest paymentRequest = new LndInvoicePaymentRequest(order, validUntil,
                network.toNetworkParameters(), response.getPaymentRequest(), response.getRHash());

        return paymentRequests.save(paymentRequest);
    }

    @Override
    public Optional<PaymentRequest> findPaymentRequestFor(Order order) {
        return paymentRequests.findByOrder(order.getId());
    }

    @Override
    public Optional<PaymentRequest> findPaymentRequestBy(PaymentRequest.PaymentRequestId paymentRequestId) {
        return paymentRequests.findById(paymentRequestId);
    }

    /**
     * Reevaluates a payment request without holding a database connection during the remote call.
     *
     * <p>The payment request is read in a short transaction, the remote node (bitcoind or lnd) is queried
     * outside any transaction, and the result is applied in a second short transaction to a freshly loaded
     * entity. The application uses a single database connection (SQLite) - holding it while waiting on a
     * remote node would block every other database access in the meantime.
     *
     * <p>If called within an existing transaction, all steps participate in it (as before).
     *
     * <p>If the payment request has become final in the meantime (e.g. it has been reevaluated concurrently),
     * it is returned unchanged.
     */
    @Override
    @Transactional(propagation = Propagation.SUPPORTS)
    public PaymentRequest reevaluatePaymentRequestById(PaymentRequest.PaymentRequestId paymentRequestId) {
        PaymentRequest paymentRequest = readOnlyTransactionTemplate.execute(status -> findPaymentRequestByIdOrThrow(paymentRequestId));
        if (paymentRequest == null || !paymentRequest.isOpen()) {
            return paymentRequest;
        }

        // invariant: do not access the database (e.g. lazy loading, shared EntityManager) outside the
        // transaction templates - otherwise resources might be bound for the remote call. Note: Repository
        // calls are fine, as they run (and release the connection) in a transaction of their own.
        Outcome outcome = evaluate(paymentRequest);

        return transactionTemplate.execute(status -> {
            PaymentRequest current = findPaymentRequestByIdOrThrow(paymentRequestId);
            if (!current.isOpen()) {
                log.debug("Payment request {} has become final in the meantime and won't be updated", paymentRequestId.getId());
                return current;
            }

            switch (outcome) {
                case COMPLETED -> current.markCompleted();
                case EXPIRED -> current.markExpired();
                case UNCHANGED -> {
                    return current;
                }
                default -> throw new IllegalStateException("Unexpected outcome: " + outcome);
            }

            return paymentRequests.save(current);
        });
    }

    private PaymentRequest findPaymentRequestByIdOrThrow(PaymentRequest.PaymentRequestId paymentRequestId) {
        return paymentRequests.findById(paymentRequestId).orElseThrow(() -> {
            String errorMessage = String.format("Payment request not found by id: %s", paymentRequestId);
            return new EntityNotFoundException(errorMessage);
        });
    }

    private enum Outcome {
        UNCHANGED,
        COMPLETED,
        EXPIRED
    }

    private Outcome evaluate(PaymentRequest paymentRequest) {
        if (paymentRequest instanceof BitcoinOnchainPaymentRequest onchainPaymentRequest) {
            return evaluateOnchainBitcoinPaymentRequest(onchainPaymentRequest);
        }

        if (paymentRequest instanceof LndInvoicePaymentRequest lightningPaymentRequest) {
            return evaluateLightningPaymentRequest(lightningPaymentRequest);
        }

        throw new UnsupportedOperationException("Cannot yet reevaluate payments of type " + paymentRequest.getClass().getSimpleName());
    }

    private Outcome evaluateOnchainBitcoinPaymentRequest(BitcoinOnchainPaymentRequest onchainPaymentRequest) {
        boolean stillValid = Instant.now().isBefore(onchainPaymentRequest.getValidUntil());

        if (!stillValid) {
            log.debug("Onchain payment request {} is expired and won't be reevaluated", onchainPaymentRequest.getId().getId());
            return Outcome.EXPIRED;
        }

        Address address = onchainPaymentRequest.toBitcoinjAddress();
        log.debug("Checking balance of address {} for onchain payment request {}", address, onchainPaymentRequest.getId().getId());

        Coin coinsReceivedByAddress;
        try {
            coinsReceivedByAddress = bitcoinClient.getReceivedByAddress(address, onchainPaymentRequest.getMinConfirmations());
        } catch (IOException e) {
            throw new RuntimeException("Error while executing 'getReceivedByAddress' via bitcoin api", e);
        }

        MonetaryAmount expectedAmount = onchainPaymentRequest.getAmount();
        MonetaryAmount receivedAmount = Money.ofMinor(bitcoin, coinsReceivedByAddress.getValue());

        boolean fullyPaid = receivedAmount.isGreaterThanOrEqualTo(expectedAmount);
        if (!fullyPaid) {
            log.debug("Onchain payment request {} has not been paid yet", onchainPaymentRequest.getId().getId());
            return Outcome.UNCHANGED;
        }

        log.info("Marking onchain payment request {} as paid", onchainPaymentRequest.getId().getId());
        return Outcome.COMPLETED;
    }

    private Outcome evaluateLightningPaymentRequest(LndInvoicePaymentRequest lightningPaymentRequest) {
        boolean stillValid = Instant.now().isBefore(lightningPaymentRequest.getValidUntil());

        if (!stillValid) {
            log.debug("Lightning payment request {} is expired and won't be reevaluated", lightningPaymentRequest.getId().getId());
            return Outcome.EXPIRED;
        }

        PaymentHash paymentHash = new PaymentHash();
        paymentHash.setRHash(Hex.decode(lightningPaymentRequest.getRhash()));

        log.debug("Checking balance of invoice {} for lightning payment request {}", lightningPaymentRequest.getRhash(), lightningPaymentRequest.getId().getId());
        Invoice invoice;
        try {
            invoice = lndApi.lookupInvoice(paymentHash);
        } catch (StatusException | ValidationException e) {
            throw new RuntimeException("Error while executing 'lookupInvoice' via lnd api", e);
        }

        if (invoice.getSettled()) {
            MonetaryAmount expectedAmount = lightningPaymentRequest.getAmount();
            MonetaryAmount receivedAmount = Money.ofMinor(bitcoin, invoice.getAmtPaidSat());

            boolean fullyPaid = receivedAmount.isGreaterThanOrEqualTo(expectedAmount);
            if (!fullyPaid) {
                log.debug("Lightning payment request {} has not been paid yet", lightningPaymentRequest.getId().getId());
                return Outcome.UNCHANGED;
            }

            log.info("Marking lightning payment request {} as paid", lightningPaymentRequest.getId().getId());
            return Outcome.COMPLETED;
        }

        if (isExpiredOrCanceled(invoice)) {
            log.debug("Invoice {} is expired and lightning payment request won't be reevaluated", lightningPaymentRequest.getId().getId());
            return Outcome.EXPIRED;
        }

        return Outcome.UNCHANGED;
    }

    /**
     * Note: An invoice's `expiry` is its lifetime in seconds relative to its creation date - not the time remaining.
     */
    private static boolean isExpiredOrCanceled(Invoice invoice) {
        if (invoice.getState() == Invoice.InvoiceState.CANCELED) {
            return true;
        }
        Instant expiresAt = Instant.ofEpochSecond(invoice.getCreationDate()).plusSeconds(invoice.getExpiry());
        return !Instant.now().isBefore(expiresAt);
    }
}
