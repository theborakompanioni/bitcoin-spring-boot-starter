package org.tbk.bitcoin.example.payreq.payment;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;

import java.util.List;

interface BitcoinOnchainPaymentRequests extends CrudRepository<BitcoinOnchainPaymentRequest, PaymentRequest.PaymentRequestId>,
        PagingAndSortingRepository<BitcoinOnchainPaymentRequest, PaymentRequest.PaymentRequestId> {

    /**
     * Returns the ids of all onchain payment requests in the given status.
     * Only ids are selected, as callers reevaluate each payment request in its own transaction.
     */
    @Query("SELECT p.id FROM BitcoinOnchainPaymentRequest p WHERE p.status = :status")
    List<PaymentRequest.PaymentRequestId> findIdsByStatus(@Param("status") PaymentRequest.Status status);
}
