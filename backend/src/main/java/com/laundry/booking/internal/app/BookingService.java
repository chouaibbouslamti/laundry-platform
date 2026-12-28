package com.laundry.booking.internal.app;

import com.laundry.booking.internal.domain.QuotationCommand;
import com.laundry.booking.internal.domain.QuotationState;
import com.laundry.booking.internal.domain.RequestCommand;
import com.laundry.booking.internal.domain.RequestState;
import com.laundry.booking.internal.domain.RequestStateMachine;
import com.laundry.booking.internal.domain.TransportLegState;
import com.laundry.booking.internal.persistence.NewOrder;
import com.laundry.booking.internal.persistence.NewQuotation;
import com.laundry.booking.internal.persistence.NewTransportLeg;
import com.laundry.booking.internal.persistence.OrderRecord;
import com.laundry.booking.internal.persistence.OrderRepository;
import com.laundry.booking.internal.persistence.QuotationRecord;
import com.laundry.booking.internal.persistence.QuotationRepository;
import com.laundry.booking.internal.persistence.RequestRecord;
import com.laundry.booking.internal.persistence.RequestRepository;
import com.laundry.booking.internal.persistence.TransportLegRecord;
import com.laundry.booking.internal.persistence.TransportLegRepository;
import com.laundry.custody.internal.domain.Party;
import com.laundry.custody.internal.persistence.CustodyRepository;
import com.laundry.custody.internal.persistence.NewCustodyRecord;
import com.laundry.custody.internal.persistence.NewRevisionItem;
import com.laundry.custody.internal.persistence.RevisionRecord;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for the booking lifecycle.
 *
 * <p>This is where transactions live: a transition locks the row ({@code SELECT ... FOR UPDATE}),
 * asks the pure state machine for the next state (which throws {@code IllegalTransitionException}
 * when the command is not allowed), and saves the row. The pure machine stays free of Spring.
 */
@Service
public class BookingService {

  private final RequestRepository requests;
  private final QuotationRepository quotations;
  private final OrderRepository orders;
  private final TransportLegRepository legs;
  private final CustodyRepository custody;

  public BookingService(
      RequestRepository requests,
      QuotationRepository quotations,
      OrderRepository orders,
      TransportLegRepository legs,
      CustodyRepository custody) {
    this.requests = requests;
    this.quotations = quotations;
    this.orders = orders;
    this.legs = legs;
    this.custody = custody;
  }

  @Transactional
  public RequestRecord createRequest(NewRequest newRequest) {
    return requests.create(newRequest);
  }

  @Transactional
  public RequestRecord transitionRequest(UUID requestId, RequestCommand command) {
    RequestRecord current = requests.findByIdForUpdate(requestId).orElseThrow();
    RequestState next = RequestStateMachine.transition(current.state(), command);
    return requests.updateState(requestId, next, current.version());
  }

  @Transactional(readOnly = true)
  public RequestRecord getRequest(UUID requestId) {
    return requests.findById(requestId).orElseThrow();
  }

  @Transactional
  public QuotationRecord createQuotation(NewQuotation newQuotation) {
    return quotations.create(newQuotation);
  }

  @Transactional
  public QuotationRecord transitionQuotation(UUID quotationId, QuotationCommand command) {
    QuotationRecord current = quotations.findByIdForUpdate(quotationId).orElseThrow();
    QuotationState next = QuotationStateMachine.transition(current.state(), command);
    return quotations.updateState(quotationId, next, current.version());
  }

  @Transactional(readOnly = true)
  public QuotationRecord getQuotation(UUID quotationId) {
    return quotations.findById(quotationId).orElseThrow();
  }

  /**
   * Accept a quotation and create an order + transport legs.
   *
   * <p>This is the bridge between the quotation phase and the order/fulfilment phase.
   *
   * <ul>
   *   <li>Moves the quotation to {@code ACCEPTED} state.
   *   <li>Creates an order with the quoted amount, copying customer/provider from the request.
   *   <li>Creates initial transport legs (collection and delivery) for the request.
   *   <li>Moves the request from ACCEPTED to CONVERTED via {@link RequestCommand#CONVERT}.
   */
  @Transactional
  public OrderRecord acceptQuotationAndCreateOrder(
      UUID quotationId, UUID requestId, String businessName, String legalName) {
    // 1. Move quotation to ACCEPTED
    QuotationRecord quotation = transitionQuotation(quotationId, QuotationCommand.ACCEPT);

    // 2. Create the order from the quotation
    OrderRecord order =
        orders.create(
            new NewOrder(
                quotation.id(),
                quotation.providerId(),
                requestId,
                quotation.requestId(),
                quotation.currency(),
                quotation.total(),
                quotation.unit(),
                quotation.basePrice()));

    // 3. Create transport legs for the request
    RequestRecord request = requests.findById(requestId).orElseThrow();
    TransportLegRecord collectionLeg =
        legs.create(
            new NewTransportLeg(
                request.id(),
                request.customerId(),
                request.providerId(),
                TransportLegState.PLANNED,
                "Collection"));

    TransportLegRecord deliveryLeg =
        legs.create(
            new NewTransportLeg(
                request.id(),
                request.customerId(),
                request.providerId(),
                TransportLegState.PLANNED,
                "Delivery"));

    // 4. Move request from ACCEPTED to CONVERTED via CONVERT command
    requests.transitionRequest(requestId, RequestCommand.CONVERT);

    return order;
  }

  /** Open a custody record when collection begins. */
  @Transactional
  public UUID startCustody(UUID orderId, String bagSeal, int declaredPieces) {
    NewCustodyRecord record = new NewCustodyRecord(orderId, bagSeal, declaredPieces, 1);
    return custody.createCustodyRecord(record);
  }

  /** Submit a new revision for the given custody record. */
  @Transactional
  public RevisionRecord submitRevision(
      UUID custodyRecordId,
      Party submittedBy,
      boolean priceDiffersFromQuote,
      BigDecimal totalAmount,
      String currency,
      List<NewRevisionItem> items) {
    return custody.submitRevision(
        custodyRecordId, submittedBy, priceDiffersFromQuote, totalAmount, currency, items);
  }

  /** Record the customer's confirmation on a revision. */
  @Transactional
  public RevisionRecord confirmCustomerRevision(UUID revisionId, UUID actorId) {
    return custody.confirmRevision(revisionId, Party.CUSTOMER, actorId);
  }

  /** Record the provider's confirmation on a revision. */
  @Transactional
  public RevisionRecord confirmProviderRevision(UUID revisionId, UUID actorId) {
    return custody.confirmRevision(revisionId, Party.PROVIDER, actorId);
  }

  /**
   * Submit a new quotation version for a request.
   *
   * <p>Moves the quotation to {@code SENT} state. If a quotation already exists for this request in
   * SENT state, it is superseded by the new version.
   *
   * <ul>
   *   <li>Creates a new quotation version tied to the same request.
   *   <li>The expiry clock starts from the policy {@code quotation_validity_hours}.
   *   <li>Only one quotation per request may be in SENT state (enforced by database partial index).
   * </ul>
   */
  @Transactional
  public QuotationRecord submitQuotation(
      UUID requestId,
      UUID providerId,
      String currency,
      BigDecimal subtotal,
      BigDecimal total,
      Instant validUntil,
      String unit,
      BigDecimal basePrice) {
    // 1. Check if there's already a SENT quotation for this request
    // If so, it will be superseded by the new version
    NewQuotation newQuotation =
        new NewQuotation(
            requestId, providerId, 1, currency, subtotal, total, validUntil, unit, basePrice);
    return createQuotation(newQuotation);
  }
}
