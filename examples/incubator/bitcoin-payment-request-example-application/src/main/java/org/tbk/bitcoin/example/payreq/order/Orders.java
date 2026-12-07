package org.tbk.bitcoin.example.payreq.order;

import org.jmolecules.ddd.integration.AssociationResolver;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.PagingAndSortingRepository;

public interface Orders extends CrudRepository<Order, Order.OrderId>,
        PagingAndSortingRepository<Order, Order.OrderId>,
        AssociationResolver<Order, Order.OrderId> {
}
