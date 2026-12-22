package dev.processplatform.board.consumer.adapters.in.stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.application.service.ReconcileCapacityWaits;
import io.smallrye.mutiny.Uni;

class ReconcilerHandlerTest {

  private static final ObjectMapper JSON = new ObjectMapper();

  private final ReconcileCapacityWaits reconcile = mock(
      ReconcileCapacityWaits.class);
  private final ReconcilerHandler handler = new ReconcilerHandler(JSON,
      reconcile);

  private String handled() throws IOException {
    ByteArrayOutputStream output = new ByteArrayOutputStream();
    handler.handleRequest(new ByteArrayInputStream(
        "{\"source\":\"aws.events\"}".getBytes(StandardCharsets.UTF_8)),
        output, null);
    return output.toString(StandardCharsets.UTF_8);
  }

  @Test
  void answersTheSummaryOfTheRun() throws IOException {
    when(reconcile.execute()).thenReturn(Uni.createFrom()
        .item(new ReconcileCapacityWaits.Report(4, 1, 1, 2, 0, 0)));

    assertEquals("{\"found\":4,\"admitted\":1,\"settled\":1,\"expired\":2,"
        + "\"failed\":0,\"deferred\":0,\"stopped\":false}", handled());
  }

  @Test
  void answersWhatWasLeftForTheNextRun() throws IOException {
    when(reconcile.execute()).thenReturn(Uni.createFrom()
        .item(new ReconcileCapacityWaits.Report(250, 0, 0, 100, 0, 150)));

    assertEquals("{\"found\":250,\"admitted\":0,\"settled\":0,"
        + "\"expired\":100,\"failed\":0,\"deferred\":150,"
        + "\"stopped\":false}", handled());
  }

  @Test
  void stopsWithoutFailingTheInvocation() throws IOException {
    when(reconcile.execute()).thenReturn(
        Uni.createFrom().failure(new IllegalStateException("fora do ar")));

    assertEquals("{\"stopped\":true}", handled());
  }

  @Test
  void requiresTheReaderAndTheReconciler() {
    assertThrows(NullPointerException.class,
        () -> new ReconcilerHandler(null, reconcile));
    assertThrows(NullPointerException.class,
        () -> new ReconcilerHandler(JSON, null));
  }
}
