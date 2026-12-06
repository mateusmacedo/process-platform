package dev.playground.board.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.playground.board.core.BoardError;
import dev.playground.board.core.BoardError.FieldRefusal;
import dev.playground.rest.errors.ErrorResponse;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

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
            (Function<String, BoardError>) BoardError::legacyFieldTooLarge,
            413, "legacy_field_too_large"));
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
