package com.laundry.fulfilment.internal.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.PostgresTestSupport;
import com.laundry.fulfilment.internal.domain.Hold;
import com.laundry.fulfilment.internal.domain.LaundryOrder;
import com.laundry.fulfilment.internal.domain.OrderCommand;
import com.laundry.fulfilment.internal.domain.OrderState;
import com.laundry.fulfilment.internal.domain.PaymentStatus;
import com.laundry.fulfilment.internal.domain.TransportLegCommand;
import com.laundry.fulfilment.internal.domain.TransportLegState;
import com.laundry.fulfilment.internal.persistence.NewOrder;
import com.laundry.fulfilment.internal.persistence.NewTransportLeg;
import com.laundry.fulfilment.internal.persistence.OrderRecord;
import com.laundry.fulfilment.internal.persistence.OrderRepository;
import com.laundry.fulfilment.internal.persistence.TransportLegRecord;
import com.laundry.shared.ConcurrentUpdateException;
import com.laundry.shared.IllegalTransitionException;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Persistence tests for orders, transport legs and the database constraints that mirror the pure
 * order invariants (paid before completion, payment only in late states, processing step only after
 * processing started).
 */
@SpringBootTest
class OrderIntegrationTest extends PostgresTestSupport {

  @Autowired private OrderService orders;
  @Autowired private OrderRepository orderRepository;
  @Autowired private JdbcClient jdbc;

  private static NewOrder newOrder() {
    return new NewOrder(
        UUID.randomUUID(),
        UUID.randomUUID(),
        UUID.randomUUID(),
        UUID.randomUUID(),
        "MAD",
        new BigDecimal("150.00"),
        new BigDecimal("0.1000"),
        1);
  }

  private OrderRecord applyAll(UUID orderId, OrderCommand... commands) {
    OrderRecord current = null;
    for (OrderCommand command : commands) {
      current = orders.apply(orderId, command);
    }
    assertThat(current).isNotNull();
    return current;
  }

  @Test
  void happyPathReachesCompletedOnlyWhenPaid() {
    OrderRecord created = orders.createOrder(newOrder());
    assertThat(created.id()).isNotNull();
    assertThat(created.order().state()).isEqualTo(OrderState.AWAITING_COLLECTION);
    assertThat(created.order().hold()).isEqualTo(Hold.NONE);
    assertThat(created.order().paymentStatus()).isEqualTo(PaymentStatus.UNPAID);
    assertThat(created.order().processingStep()).isZero();
    assertThat(created.version()).isZero();

    orders.apply(created.id(), OrderCommand.COLLECT);
    orders.apply(created.id(), OrderCommand.SUBMIT_INVENTORY_REVISION);
    orders.apply(created.id(), OrderCommand.LOCK_INVENTORY_SAME_PRICE);
    orders.apply(created.id(), OrderCommand.START_PROCESSING);
    orders.apply(created.id(), OrderCommand.ADVANCE_PROCESSING_STEP);
    OrderRecord twoStepsDone = orders.apply(created.id(), OrderCommand.ADVANCE_PROCESSING_STEP);
    assertThat(twoStepsDone.order().state()).isEqualTo(OrderState.IN_PROCESSING);
    assertThat(twoStepsDone.order().processingStep()).isEqualTo(2);

    OrderRecord ready =
        applyAll(
            created.id(),
            OrderCommand.PASS_RETURN_INSPECTION,
            OrderCommand.RECORD_CASH_PAYMENT,
            OrderCommand.HAND_OVER);
    assertThat(ready.order().state()).isEqualTo(OrderState.DELIVERED_PENDING);
    assertThat(ready.order().paymentStatus()).isEqualTo(PaymentStatus.PAID);

    OrderRecord completed = orders.apply(created.id(), OrderCommand.CONFIRM_DELIVERY);
    assertThat(completed.order().state()).isEqualTo(OrderState.COMPLETED);
    assertThat(completed.order().paymentStatus()).isEqualTo(PaymentStatus.PAID);
    assertThat(completed.order().processingStep()).isEqualTo(2);
    assertThat(completed.version()).isEqualTo(10);

    OffsetDateTime completedAt =
        jdbc.sql("SELECT completed_at FROM fulfilment_orders WHERE id = :id")
            .param("id", created.id())
            .query(OffsetDateTime.class)
            .single();
    assertThat(completedAt).isNotNull();
  }

  @Test
  void deliveryTimeoutNeverAutoCompletesAndStillRequiresPayment() {
    OrderRecord created = orders.createOrder(newOrder());
    orders.apply(created.id(), OrderCommand.COLLECT);
    orders.apply(created.id(), OrderCommand.SUBMIT_INVENTORY_REVISION);
    orders.apply(created.id(), OrderCommand.LOCK_INVENTORY_SAME_PRICE);
    orders.apply(created.id(), OrderCommand.START_PROCESSING);
    orders.apply(created.id(), OrderCommand.PASS_RETURN_INSPECTION);
    orders.apply(created.id(), OrderCommand.HAND_OVER);

    OrderRecord unconfirmed = orders.apply(created.id(), OrderCommand.EXPIRE_DELIVERY_CONFIRMATION);
    assertThat(unconfirmed.order().state()).isEqualTo(OrderState.DELIVERY_UNCONFIRMED);
    assertThat(unconfirmed.order().paymentStatus()).isEqualTo(PaymentStatus.UNPAID);

    assertThatThrownBy(() -> orders.apply(created.id(), OrderCommand.CONFIRM_DELIVERY))
        .isInstanceOf(IllegalTransitionException.class);

    OrderRecord paid = orders.apply(created.id(), OrderCommand.RECORD_CASH_PAYMENT);
    assertThat(paid.order().state()).isEqualTo(OrderState.DELIVERY_UNCONFIRMED);
    assertThat(paid.order().paymentStatus()).isEqualTo(PaymentStatus.PAID);

    OrderRecord completed = orders.apply(created.id(), OrderCommand.CONFIRM_DELIVERY);
    assertThat(completed.order().state()).isEqualTo(OrderState.COMPLETED);
  }

  @Test
  void holdBlocksEveryCommandAndResumesWhereItStopped() {
    OrderRecord created = orders.createOrder(newOrder());
    orders.apply(created.id(), OrderCommand.COLLECT);

    OrderRecord onHold = orders.placeHold(created.id(), Hold.DISPUTE);
    assertThat(onHold.order().state()).isEqualTo(OrderState.AWAITING_INTAKE);
    assertThat(onHold.order().hold()).isEqualTo(Hold.DISPUTE);
    assertThat(onHold.version()).isEqualTo(2);

    assertThatThrownBy(() -> orders.apply(created.id(), OrderCommand.SUBMIT_INVENTORY_REVISION))
        .isInstanceOf(IllegalTransitionException.class);
    assertThatThrownBy(() -> orders.placeHold(created.id(), Hold.ADMIN))
        .isInstanceOf(IllegalTransitionException.class);

    OrderRecord resumed = orders.liftHold(created.id());
    assertThat(resumed.order().hold()).isEqualTo(Hold.NONE);
    assertThat(resumed.order().state()).isEqualTo(OrderState.AWAITING_INTAKE);

    OrderRecord revised = orders.apply(created.id(), OrderCommand.SUBMIT_INVENTORY_REVISION);
    assertThat(revised.order().state()).isEqualTo(OrderState.AWAITING_CONFIRMATION);
  }

  @Test
  void staleOptimisticWriteIsRejected() {
    OrderRecord created = orders.createOrder(newOrder());
    orders.apply(created.id(), OrderCommand.COLLECT);

    assertThatThrownBy(
            () -> orderRepository.update(created.id(), LaundryOrder.initial(), created.version()))
        .isInstanceOf(ConcurrentUpdateException.class);
  }

  @Test
  void databaseChecksRejectImpossibleOrderRows() {
    OrderRecord created = orders.createOrder(newOrder());

    assertThatThrownBy(() ->
            jdbc.sql("UPDATE fulfilment_orders SET state = 'COMPLETED' WHERE id = :id")
                .param("id", created.id())
                .update())
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() ->
            jdbc.sql("UPDATE fulfilment_orders SET payment_status = 'PAID' WHERE id = :id")
                .param("id", created.id())
                .update())
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() ->
            jdbc.sql("UPDATE fulfilment_orders SET processing_step = 1 WHERE id = :id")
                .param("id", created.id())
                .update())
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(() ->
            jdbc.sql("UPDATE fulfilment_orders SET commission_rate = 1.5000 WHERE id = :id")
                .param("id", created.id())
                .update())
        .isInstanceOf(DataIntegrityViolationException.class);
  }

  @Test
  void transportLegsHaveTheirOwnStateAndUniqueLegTypePerOrder() {
    OrderRecord created = orders.createOrder(newOrder());

    TransportLegRecord pickup =
        orders.createLeg(new NewTransportLeg(created.id(), "PICKUP", "PROVIDER_COURIER"));
    TransportLegRecord delivery =
        orders.createLeg(new NewTransportLeg(created.id(), "DELIVERY", "CUSTOMER_DROP_OFF"));
    assertThat(pickup.state()).isEqualTo(TransportLegState.PLANNED);
    assertThat(delivery.state()).isEqualTo(TransportLegState.PLANNED);

    assertThatThrownBy(() ->
            orders.createLeg(new NewTransportLeg(created.id(), "PICKUP", "THIRD_PARTY_COURIER")))
        .isInstanceOf(DataIntegrityViolationException.class);
    assertThatThrownBy(
            () -> orders.createLeg(new NewTransportLeg(created.id(), "DELIVERY", "TELEPORT")))
        .isInstanceOf(DataIntegrityViolationException.class);

    assertThat(orders.applyLeg(pickup.id(), TransportLegCommand.SCHEDULE).state())
        .isEqualTo(TransportLegState.SCHEDULED);
    assertThat(orders.applyLeg(pickup.id(), TransportLegCommand.START).state())
        .isEqualTo(TransportLegState.EN_ROUTE);
    assertThat(orders.applyLeg(pickup.id(), TransportLegCommand.ARRIVE).state())
        .isEqualTo(TransportLegState.ARRIVED);
    TransportLegRecord done = orders.applyLeg(pickup.id(), TransportLegCommand.COMPLETE);
    assertThat(done.state()).isEqualTo(TransportLegState.DONE);
    assertThat(done.version()).isEqualTo(4);

    assertThatThrownBy(() -> orders.applyLeg(pickup.id(), TransportLegCommand.CANCEL))
        .isInstanceOf(IllegalTransitionException.class);

    OrderRecord untouched = orders.getOrder(created.id());
    assertThat(untouched.order().state()).isEqualTo(OrderState.AWAITING_COLLECTION);
    assertThat(untouched.version()).isZero();
  }
}
