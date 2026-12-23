package com.laundry.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.laundry.booking.internal.domain.RequestCommand;
import com.laundry.booking.internal.domain.RequestState;
import com.laundry.booking.internal.domain.RequestStateMachine;
import com.laundry.shared.IllegalTransitionException;
import org.junit.jupiter.api.Test;

/** Example tests for a laundry request's state machine. */
class RequestStateMachineTest {

  @Test
  void initialRequestIsSubmitted() {
    assertThat(RequestStateMachine.initialState()).isEqualTo(RequestState.SUBMITTED);
  }

  @Test
  void providerAcceptanceOpensQuotationNegotiationAndConversion() {
    RequestState accepted =
        RequestStateMachine.transition(RequestState.SUBMITTED, RequestCommand.ACCEPT_REQUEST);
    assertThat(accepted).isEqualTo(RequestState.ACCEPTED);

    RequestState converted = RequestStateMachine.transition(accepted, RequestCommand.CONVERT);
    assertThat(converted).isEqualTo(RequestState.CONVERTED);
    assertThat(RequestStateMachine.isTerminal(converted)).isTrue();
  }

  @Test
  void providerCanDeclineOnlyASubmittedRequest() {
    assertThat(
            RequestStateMachine.transition(RequestState.SUBMITTED, RequestCommand.DECLINE_REQUEST))
        .isEqualTo(RequestState.DECLINED);
    assertThatThrownBy(() ->
            RequestStateMachine.transition(RequestState.ACCEPTED, RequestCommand.DECLINE_REQUEST))
        .isInstanceOf(IllegalTransitionException.class);
  }

  @Test
  void openRequestCanBeCancelledOrExpire() {
    for (RequestState open : new RequestState[] {RequestState.SUBMITTED, RequestState.ACCEPTED}) {
      assertThat(RequestStateMachine.transition(open, RequestCommand.CANCEL_REQUEST))
          .isEqualTo(RequestState.CANCELLED);
      assertThat(RequestStateMachine.transition(open, RequestCommand.EXPIRE_REQUEST))
          .isEqualTo(RequestState.EXPIRED);
    }
  }

  @Test
  void onlyAnAcceptedRequestCanBeConverted() {
    assertThatThrownBy(
            () -> RequestStateMachine.transition(RequestState.SUBMITTED, RequestCommand.CONVERT))
        .isInstanceOf(IllegalTransitionException.class);
    for (RequestState terminal :
        new RequestState[] {
          RequestState.DECLINED,
          RequestState.CANCELLED,
          RequestState.EXPIRED,
          RequestState.CONVERTED
        }) {
      assertThat(RequestStateMachine.isTerminal(terminal)).isTrue();
      assertThat(RequestStateMachine.allowedCommands(terminal)).isEmpty();
      for (RequestCommand command : RequestCommand.values()) {
        assertThatThrownBy(() -> RequestStateMachine.transition(terminal, command))
            .isInstanceOf(IllegalTransitionException.class);
      }
    }
  }
}
