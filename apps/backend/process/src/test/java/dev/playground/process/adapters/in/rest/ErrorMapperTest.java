package dev.playground.process.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.playground.process.core.ProcessError;
import dev.playground.rest.errors.ErrorResponse;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;
import dev.playground.process.core.domain.model.ValidationIssue;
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
        Arguments.of(
            (Function<String, ProcessError>) ProcessError::invalidInput,
            400, "invalid_input"),
        Arguments.of((Function<String, ProcessError>) ProcessError::forbidden,
            403, "forbidden"),
        Arguments.of((Function<String, ProcessError>) ProcessError::notFound,
            404, "not_found"),
        Arguments.of((Function<String, ProcessError>) ProcessError::conflict,
            409, "conflict"),
        Arguments.of((Function<String, ProcessError>) ProcessError::nameTaken,
            409, "name_taken"),
        Arguments.of(
            (Function<String, ProcessError>) ProcessError::preconditionFailed,
            412, "precondition_failed"),
        Arguments.of(
            (Function<String, ProcessError>) ProcessError::revisionAlreadyPublished,
            409, "revision_already_published"),
        Arguments.of(
            (Function<String, ProcessError>) ProcessError::preconditionRequired,
            428, "precondition_required"),
        Arguments.of(
            (Function<String, ProcessError>) ProcessError::idempotencyKeyReused,
            409, "idempotency_key_reused"));
  }

  @Test
  void answersTheInvalidGraphWithTheIssuesInsideTheError() {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");
    ValidationIssue issue = ValidationIssue.ofNode("missing-end", "n-1",
        "Falta o Fim");

    Response response = mapper.domain(
        ProcessError.invalidGraph("O grafo tem erros", List.of(issue)),
        headers);

    assertEquals(422, response.getStatus());
    InvalidGraphResponse body = (InvalidGraphResponse) response.getEntity();
    assertEquals("invalid_graph", body.error().code());
    assertEquals("req-1", body.error().requestId());
    assertEquals(IssueResponse.of(issue), body.error().issues().get(0));
  }

  @ParameterizedTest(name = "{2} vira {1}")
  @MethodSource("domainErrors")
  void translatesEachDomainErrorToItsStatusAndCode(
      Function<String, ProcessError> error, int status, String code) {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");

    Response response = mapper.domain(error.apply("Motivo"), headers);

    assertEquals(status, response.getStatus());
    assertEquals(ErrorResponse.of(code, "Motivo", "req-1"),
        response.getEntity());
  }
}
