package org.tbk.bitcoin.example.payreq.payment;

import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;

import java.util.Optional;

interface LndInvoicePaymentRequests extends CrudRepository<LndInvoicePaymentRequest, PaymentRequest.PaymentRequestId>,
        PagingAndSortingRepository<LndInvoicePaymentRequest, PaymentRequest.PaymentRequestId> {

    Optional<LndInvoicePaymentRequest> findByRhash(String rHash);
}