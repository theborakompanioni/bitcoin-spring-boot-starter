package org.tbk.bitcoin.example.payreq.exchangerate;

import org.jmolecules.ddd.integration.AssociationResolver;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

public interface ExchangeRates extends CrudRepository<ExchangeRate, ExchangeRate.ExchangeRateId>,
        PagingAndSortingRepository<ExchangeRate, ExchangeRate.ExchangeRateId>,
        AssociationResolver<ExchangeRate, ExchangeRate.ExchangeRateId> {

    /**
     * Deletes all exchange rates created before the given instant (in a single statement).
     *
     * @param threshold exchange rates created before this instant are deleted
     * @return the number of deleted exchange rates
     */
    @Modifying
    @Transactional
    @Query("DELETE FROM ExchangeRate e WHERE e.createdAt < :threshold")
    int deleteByCreatedAtBefore(@Param("threshold") Instant threshold);
}
