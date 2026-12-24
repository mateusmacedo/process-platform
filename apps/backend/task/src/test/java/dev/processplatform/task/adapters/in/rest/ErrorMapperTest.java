package dev.processplatform.task.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.task.core.TaskError;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

class ErrorMapperTest {

  private final ErrorMapper mapper = new ErrorMapper();
  private final HttpHeaders headers = mock(HttpHeaders.class);

  static Stream<Arguments> domainErrors() {
    return Stream.of(
        Arguments.of((Function<String, TaskError>) TaskError::invalidInput,
            400, "invalid_input"),
        Arguments.of((Function<String, TaskError>) TaskError::forbidden,
            403, "forbidden"),
        Arguments.of((Function<String, TaskError>) TaskError::notFound,
            404, "not_found"),
        Arguments.of((Function<String, TaskError>) TaskError::conflict,
            409, "conflict"),
        Arguments.of((Function<String, TaskError>) TaskError::taskClosed,
            409, "task_closed"),
        Arguments.of((Function<String, TaskError>) TaskError::runPaused,
            409, "run_paused"),
        Arguments.of(
            (Function<String, TaskError>) TaskError::idempotencyKeyReused,
            409, "idempotency_key_reused"),
        Arguments.of((Function<String, TaskError>) TaskError::notEligible,
            403, "not_eligible"),
        Arguments.of((Function<String, TaskError>) TaskError::notAssignee,
            403, "not_assignee"),
        Arguments.of(
            (Function<String, TaskError>) TaskError::taskAlreadyClaimed, 409,
            "task_already_claimed"),
        Arguments.of((Function<String, TaskError>) TaskError::taskExpired,
            409, "task_expired"),
        Arguments.of((Function<String, TaskError>) TaskError::taskSuperseded,
            409, "task_superseded"),
        Arguments.of(
            (Function<String, TaskError>) message -> TaskError
                .assigneeNotMember(message, List.of()),
            422, "assignee_not_member"),
        Arguments.of(
            (Function<String, TaskError>) TaskError::changesCursorExpired, 410,
            "changes_cursor_expired"),
        Arguments.of(
            (Function<String, TaskError>) TaskError::fileTypeNotAccepted, 400,
            "file_type_not_accepted"),
        Arguments.of((Function<String, TaskError>) TaskError::tooManyFiles,
            409, "too_many_files"),
        Arguments.of((Function<String, TaskError>) TaskError::fileTooLarge,
            413, "file_too_large"));
  }

  @ParameterizedTest(name = "{2} vira {1}")
  @MethodSource("domainErrors")
  void translatesEachDomainErrorToItsStatusAndCode(
      Function<String, TaskError> error, int status, String code) {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");

    Response response = mapper.domain(error.apply("Motivo"), headers);

    assertEquals(status, response.getStatus());
    assertEquals(ErrorResponse.of(code, "Motivo", "req-1"),
        response.getEntity());
  }
}
