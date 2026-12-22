package dev.processplatform.run.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.function.Function;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.MigrationError;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

class ErrorMapperTest {

  private final ErrorMapper mapper = new ErrorMapper();
  private final HttpHeaders headers = mock(HttpHeaders.class);

  static Stream<Arguments> domainErrors() {
    return Stream.of(
        Arguments.of((Function<String, RunError>) RunError::invalidInput,
            400, "invalid_input"),
        Arguments.of((Function<String, RunError>) RunError::forbidden,
            403, "forbidden"),
        Arguments.of((Function<String, RunError>) RunError::notFound,
            404, "not_found"),
        Arguments.of((Function<String, RunError>) RunError::conflict,
            409, "conflict"),
        Arguments.of((Function<String, RunError>) RunError::runClosed,
            409, "run_closed"),
        Arguments.of((Function<String, RunError>) RunError::runPaused,
            409, "run_paused"),
        Arguments.of((Function<String, RunError>) RunError::runNotPaused,
            409, "run_not_paused"),
        Arguments.of(
            (Function<String, RunError>) RunError::activationNotWaiting, 409,
            "activation_not_waiting"),
        Arguments.of(
            (Function<String, RunError>) RunError::incidentResolved, 409,
            "incident_resolved"),
        Arguments.of(
            (Function<String, RunError>) RunError::resolutionNotAllowed, 422,
            "resolution_not_allowed"),
        Arguments.of((Function<String, RunError>) RunError::runIsChild, 409,
            "run_is_child"),
        Arguments.of(
            (Function<String, RunError>) RunError::idempotencyKeyReused, 409,
            "idempotency_key_reused"),
        Arguments.of(
            (Function<String, RunError>) RunError::migrationInProgress, 409,
            "migration_in_progress"),
        Arguments.of(
            (Function<String, RunError>) RunError::changesCursorExpired, 410,
            "changes_cursor_expired"),
        Arguments.of(
            (Function<String, RunError>) RunError::runNotMigratable, 409,
            "run_not_migratable"),
        Arguments.of(
            (Function<String, RunError>) RunError::preconditionFailed, 412,
            "precondition_failed"),
        Arguments.of(
            (Function<String, RunError>) RunError::preconditionRequired, 428,
            "precondition_required"));
  }

  static Stream<Arguments> migrationErrors() {
    return Stream.of(
        Arguments.of(
            (Function<String, MigrationError>) MigrationError::invalidInput,
            400, "invalid_input"),
        Arguments.of(
            (Function<String, MigrationError>) MigrationError::planInvalid,
            422, "migration_plan_invalid"),
        Arguments.of(
            (Function<String, MigrationError>) MigrationError::planStale,
            412, "migration_plan_stale"),
        Arguments.of(
            (Function<String, MigrationError>) MigrationError::targetNotResumable,
            422, "migration_target_not_resumable"),
        Arguments.of(
            (Function<String, MigrationError>) MigrationError::analysisStale,
            409,
            "migration_analysis_stale"),
        Arguments.of(
            (Function<String, MigrationError>) MigrationError::transitionRefused,
            409, "migration_transition_refused"),
        Arguments.of(
            (Function<String, MigrationError>) MigrationError::batchLimit,
            422, "migration_batch_limit"));
  }

  @ParameterizedTest(name = "{2} vira {1}")
  @MethodSource("migrationErrors")
  void translatesEachMigrationErrorToItsStatusAndCode(
      Function<String, MigrationError> error, int status, String code) {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-2");

    Response response = mapper.migration(error.apply("Motivo"), headers);

    assertEquals(status, response.getStatus());
    assertEquals(ErrorResponse.of(code, "Motivo", "req-2"),
        response.getEntity());
  }

  @ParameterizedTest(name = "{2} vira {1}")
  @MethodSource("domainErrors")
  void translatesEachDomainErrorToItsStatusAndCode(
      Function<String, RunError> error, int status, String code) {
    when(headers.getHeaderString("X-Request-Id")).thenReturn("req-1");

    Response response = mapper.domain(error.apply("Motivo"), headers);

    assertEquals(status, response.getStatus());
    assertEquals(ErrorResponse.of(code, "Motivo", "req-1"),
        response.getEntity());
  }
}
