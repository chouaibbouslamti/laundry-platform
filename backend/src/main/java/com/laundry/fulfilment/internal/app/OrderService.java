package com.laundry.fulfilment.internal.app;

import com.laundry.fulfilment.FulfilmentApi;
import com.laundry.fulfilment.OrderCreated;
import com.laundry.fulfilment.OrderSummary;
import com.laundry.fulfilment.internal.domain.Hold;
import com.laundry.fulfilment.internal.domain.LaundryOrder;
import com.laundry.fulfilment.internal.domain.OrderCommand;
import com.laundry.fulfilment.internal.domain.TransportLegCommand;
import com.laundry.fulfilment.internal.domain.TransportLegState;
import com.laundry.fulfilment.internal.domain.TransportLegStateMachine;
import com.laundry.fulfilment.internal.persistence.NewOrder;
import com.laundry.fulfilment.internal.persistence.NewTransportLeg;
import com.laundry.fulfilment.internal.persistence.OrderRecord;
import com.laundry.fulfilment.internal.persistence.OrderRepository;
import com.laundry.fulfilment.internal.persistence.TransportLegRecord;
import com.laundry.fulfilment.internal.persistence.TransportLegRepository;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for orders and transport legs.
 *
 * <p>Each transition runs in one transaction: lock the row ({@code SELECT ... FOR UPDATE}), apply
 * the pure {@link LaundryOrder} or {@code TransportLegStateMachine} rule, then save with the
 * optimistic {@code version} check. Illegal commands throw {@code IllegalTransitionException}
 * before anything is written.
 *
 * <p>It also implements {@link FulfilmentApi}, the narrow public contract other modules use (for
 * example {@code money} when cash is recorded).
 */
@Service
public class OrderService implements FulfilmentApi {

  private final OrderRepository orders;
  private final TransportLegRepository legs;
  private final ApplicationEventPublisher events;

  public OrderService(
      OrderRepository orders, TransportLegRepository legs, ApplicationEventPublisher events) {
    this.orders = orders;
    this.legs = legs;
    this.events = events;
  }

  /**
   * Inserts an order and publishes {@link OrderCreated} inside the transaction. Synchronous
   * listeners (the commission snapshot in {@code money}) commit or roll back with the order.
   */
  @Transactional
  public OrderRecord createOrder(NewOrder newOrder) {
    OrderRecord created = orders.create(newOrder);
    events.publishEvent(new OrderCreated(created.id()));
    return created;
  }

  @Transactional(readOnly = true)
  public OrderRecord getOrder(UUID orderId) {
    return orders.findById(orderId).orElseThrow();
  }

  /** Returns the public summary of an order, or throws if it does not exist. */
  @Override
  @Transactional(readOnly = true)
  public OrderSummary requireOrder(UUID orderId) {
    return orders
        .findSummaryById(orderId)
        .orElseThrow(() -> new NoSuchElementException("Order " + orderId));
  }

  /**
   * Applies {@code RECORD_CASH_PAYMENT} through the pure order machine and the row lock, then
   * returns the updated summary. Called by {@code money} when cash is recorded at handover.
   */
  @Override
  @Transactional
  public OrderSummary recordCashPayment(UUID orderId) {
    OrderRecord current =
        orders
            .findByIdForUpdate(orderId)
            .orElseThrow(() -> new NoSuchElementException("Order " + orderId));
    LaundryOrder next = current.order().apply(OrderCommand.RECORD_CASH_PAYMENT);
    orders.update(orderId, next, current.version());
    return requireOrder(orderId);
  }

  /** Applies one progress command to the order and persists the resulting aggregate. */
  @Transactional
  public OrderRecord apply(UUID orderId, OrderCommand command) {
    OrderRecord current = orders.findByIdForUpdate(orderId).orElseThrow();
    LaundryOrder next = current.order().apply(command);
    return orders.update(orderId, next, current.version());
  }

  /** Places a dispute or admin hold without changing state, payment or processing step. */
  @Transactional
  public OrderRecord placeHold(UUID orderId, Hold hold) {
    OrderRecord current = orders.findByIdForUpdate(orderId).orElseThrow();
    LaundryOrder next = current.order().placeHold(hold);
    return orders.update(orderId, next, current.version());
  }

  /** Lifts the active hold; the order resumes exactly where it stopped. */
  @Transactional
  public OrderRecord liftHold(UUID orderId) {
    OrderRecord current = orders.findByIdForUpdate(orderId).orElseThrow();
    LaundryOrder next = current.order().liftHold();
    return orders.update(orderId, next, current.version());
  }

  @Transactional
  public TransportLegRecord createLeg(NewTransportLeg newLeg) {
    return legs.create(newLeg);
  }

  @Transactional(readOnly = true)
  public TransportLegRecord getLeg(UUID legId) {
    return legs.findById(legId).orElseThrow();
  }

  /** Applies one command to a transport leg; the order is never touched here. */
  @Transactional
  public TransportLegRecord applyLeg(UUID legId, TransportLegCommand command) {
    TransportLegRecord current = legs.findByIdForUpdate(legId).orElseThrow();
    TransportLegState next = TransportLegStateMachine.transition(current.state(), command);
    return legs.updateState(legId, next, current.version());
  }
}
