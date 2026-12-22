package dev.processplatform.board.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.rest.errors.ErrorResponse;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

class ErrorMapperTest {

  private final ErrorMapper mapper = new ErrorMapper();
  private final HttpHeaders headers = mock(HttpHeaders.class);

  static Stream<Arguments> domainErrors() {
    return Stream.of(
        Arguments.of((Function<String, BoardError>) BoardError::invalidInput,
            400, "invalid_input"),
        Arguments.of((Function<String, BoardError>) BoardError::forbidden,
            403, "forbidden"),
        Arguments.of((Function<String, BoardError>) BoardError::notFound,
            404, "not_found"),
        Arguments.of((Function<String, BoardError>) BoardError::conflict,
            409, "conflict"),
        Arguments.of(
            (Function<String, BoardError>) BoardError::preconditionFailed, 412,
            "precondition_failed"),
        Arguments.of((Function<String, BoardError>) message -> BoardError
            .columnWipLimit(message, "column-1", 3, 3), 409,
            "column_wip_limit"),
        Arguments.of((Function<String, BoardError>) BoardError::columnLocked,
            409, "column_locked"),
        Arguments.of(
            (Function<String, BoardError>) BoardError::columnHasCards, 409,
            "column_has_cards"),
        Arguments.of(
            (Function<String, BoardError>) BoardError::columnWipBelowOccupancy,
            409, "column_wip_below_occupancy"),
        Arguments.of((Function<String, BoardError>) BoardError::boardHasCards,
            409, "board_has_cards"),
        Arguments.of(
            (Function<String, BoardError>) BoardError::idempotencyKeyReused,
            409, "idempotency_key_reused"),
        Arguments.of((Function<String, BoardError>) BoardError::cardTypeInUse,
            409, "card_type_in_use"),
        Arguments.of(
            (Function<String, BoardError>) BoardError::attachmentTooLarge, 413,
            "attachment_too_large"),
        Arguments.of((Function<String, BoardError>) BoardError::cardBlocked,
            409, "card_blocked"),
        Arguments.of(
            (Function<String, BoardError>) BoardError::cardHasActiveRun, 409,
            "card_has_active_run"),
        Arguments.of(
            (Function<String, BoardError>) BoardError::processUnavailable,
            503, "process_unavailable"),
        Arguments.of((Function<String, BoardError>) BoardError::columnInUse,
            409, "column_in_use"),
        Arguments.of((Function<String, BoardError>) BoardError::taskClosed,
            409, "task_closed"),
        Arguments.of((Function<String, BoardError>) BoardError::taskDelegated,
            409, "task_delegated"),
        Arguments.of((Function<String, BoardError>) BoardError::runPaused,
            409, "run_paused"),
        Arguments.of(
            (Function<String, BoardError>) BoardError::taskUnavailable, 503,
            "task_unavailable"),
        Arguments.of(
            (Function<String, BoardError>) BoardError::capacityWaitNotExpired,
            409, "capacity_wait_not_expired"),
        Arguments.of(
            (Function<String, BoardError>) BoardError::changesCursorExpired,
            410, "changes_cursor_expired"));
  }

  @Test
  void answersTheGuardedColumnWithTheActionsTheProcessOffers() {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");
    BoardError refused = BoardError.cardGuardedColumn("Protegida",
        List.of("decide_task", "cancel_run"));

    Response response = mapper.domain(refused, headers);

    assertEquals(409, response.getStatus());
    assertEquals(new GuardedColumnResponse(new GuardedColumnResponse.Detail(
        "card_guarded_column", "Protegida", "req-1",
        List.of("decide_task", "cancel_run"))), response.getEntity());
  }

  @ParameterizedTest(name = "{2} vira {1}")
  @MethodSource("domainErrors")
  void translatesEachDomainErrorToItsStatusAndCode(
      Function<String, BoardError> error, int status, String code) {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");

    Response response = mapper.domain(error.apply("Motivo"), headers);

    assertEquals(status, response.getStatus());
    assertEquals(ErrorResponse.of(code, "Motivo", "req-1"),
        response.getEntity());
  }

  @Test
  void answersTheRefusedBindingWithItsFields() {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");
    BoardError refused = BoardError.bindingInvalid("Recusado",
        List.of(new FieldRefusal("processVersion",
            "A versão 5 do processo não está publicada.")));

    Response response = mapper.domain(refused, headers);

    assertEquals(422, response.getStatus());
    assertEquals(ErrorResponse.of("binding_invalid", "Recusado", "req-1",
        List.of(new ErrorResponse.Field("processVersion",
            "A versão 5 do processo não está publicada."))),
        response.getEntity());
  }

  @Test
  void answersTheValuesRefusedByTheTypeWithTheirFields() {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");
    BoardError refused = BoardError.invalidCardFields("Recusados", List
        .of(new FieldRefusal("amount", "O campo Valor recebe um número.")));

    Response response = mapper.domain(refused, headers);

    assertEquals(422, response.getStatus());
    assertEquals(ErrorResponse.of("invalid_card_fields", "Recusados", "req-1",
        List.of(new ErrorResponse.Field("amount",
            "O campo Valor recebe um número."))),
        response.getEntity());
  }
}
