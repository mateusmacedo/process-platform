package dev.processplatform.integration.consumer.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.ConnectException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.machine.client.WorkspaceStatusClient;
import dev.processplatform.tracing.fixtures.MeasureLines;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;

class AccessWorkspaceStatusTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final String NOT_FOUND = "{\"error\":{\"code\":\"not_found\"}}";

  private static boolean isDeleted(WorkspaceStatusClient access) {
    return new AccessWorkspaceStatus(access).isDeleted(WORKSPACE).await()
        .atMost(Duration.ofSeconds(30));
  }

  private static WorkspaceStatusClient failing(Throwable failure) {
    return (workspace, requestId) -> Uni.createFrom().failure(failure);
  }

  private static WorkspaceStatusClient answering(int status) {
    return failing(new WebApplicationException(
        Response.status(status).entity(NOT_FOUND).build()));
  }

  @Test
  void asksForTheWorkspaceAndAnswersActive() {
    assertFalse(isDeleted((workspace, requestId) -> {
      assertEquals("w-1", workspace);
      return Uni.createFrom().voidItem();
    }));
  }

  @Test
  void answersDeletedForTheNotFoundOfTheAccess() {
    assertTrue(isDeleted(answering(404)));
  }

  @ParameterizedTest
  @ValueSource(ints = {403, 500, 503})
  void neverAnswersActiveNorDeletedForARefusal(int status) {
    WorkspaceStatusClient access = answering(status);

    assertThrows(IntegrationError.class,
        () -> isDeleted(access));
  }

  @Test
  void failsWhenTheAccessDoesNotAnswerInTime() {
    WorkspaceStatusClient access = failing(new TimeoutException("prazo"));

    assertThrows(IntegrationError.class,
        () -> isDeleted(access));
  }

  @Test
  void failsWhenTheConnectionIsRefused() {
    WorkspaceStatusClient access = failing(
        new ProcessingException(new ConnectException("recusada")));

    assertThrows(IntegrationError.class,
        () -> isDeleted(access));
  }

  @Test
  void logsAndMeasuresTheQueryThatHadNoAnswer() throws Exception {
    WorkspaceStatusClient unavailable = answering(503);

    try (MeasureLines measures = MeasureLines.capture()) {
      assertThrows(RuntimeException.class, () -> isDeleted(unavailable));

      List<String> lines = measures.of("WorkspaceStatusUnavailable");
      assertEquals(1, lines.size());
      assertEquals("webhook",
          new ObjectMapper().readTree(lines.getFirst()).path("effect")
              .asText());
    }
  }
}
