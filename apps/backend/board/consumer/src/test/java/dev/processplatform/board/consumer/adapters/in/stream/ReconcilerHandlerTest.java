package dev.processplatform.board.consumer.adapters.in.stream;

import dev.processplatform.tracing.fixtures.MeasureLines;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.application.service.Handling;
import dev.processplatform.board.core.application.service.ReconcileCapacityWaits;
import dev.processplatform.board.core.application.service.ReconcileWaitingOccurrences;
import io.smallrye.mutiny.Uni;

class ReconcilerHandlerTest {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final String NO_OCCURRENCES = "\"occurrences\":{\"found\":0,"
      + "\"created\":0,\"refused\":0,\"dropped\":0,\"failed\":0,"
      + "\"deferred\":0}";

  private final ReconcileCapacityWaits reconcile = mock(
      ReconcileCapacityWaits.class);
  private final ReconcileWaitingOccurrences reconcileOccurrences = mock(
      ReconcileWaitingOccurrences.class);
  private final ReconcilerHandler handler = new ReconcilerHandler(JSON,
      reconcile, reconcileOccurrences);

  @BeforeEach
  void answerWithoutWaitingOccurrences() {
    answerOccurrences(
        new ReconcileWaitingOccurrences.Report(0, List.of(), 0, 0));
  }

  private void answerOccurrences(
      ReconcileWaitingOccurrences.Report report) {
    when(reconcileOccurrences.execute())
        .thenReturn(Uni.createFrom().item(report));
  }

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
        + "\"failed\":0,\"deferred\":0," + NO_OCCURRENCES
        + ",\"stopped\":false}", handled());
  }

  @Test
  void answersWhatWasLeftForTheNextRun() throws IOException {
    when(reconcile.execute()).thenReturn(Uni.createFrom()
        .item(new ReconcileCapacityWaits.Report(250, 0, 0, 100, 0, 150)));

    assertEquals("{\"found\":250,\"admitted\":0,\"settled\":0,"
        + "\"expired\":100,\"failed\":0,\"deferred\":150,"
        + NO_OCCURRENCES + ",\"stopped\":false}", handled());
  }

  @Test
  void measuresTheCapacityWaitOfADeletedWorkspace()
      throws IOException {
    WorkspaceId deleted = new WorkspaceId("w-1");
    when(reconcile.execute()).thenReturn(Uni.createFrom()
        .item(new ReconcileCapacityWaits.Report(2, 0, 0, 0, 1, 0,
            List.of(deleted))));

    try (MeasureLines measures = MeasureLines.capture()) {
      handled();

      assertEquals(1, measures.of("DeletedWorkspaceRefusals").size());
      assertTrue(measures.of("DeletedWorkspaceRefusals").getFirst()
          .contains("\"capacity\""));
    }
  }

  @Test
  void stopsWithoutFailingTheInvocation() throws IOException {
    when(reconcile.execute()).thenReturn(
        Uni.createFrom().failure(new IllegalStateException("fora do ar")));

    assertEquals("{\"stopped\":true}", handled());
  }

  @Test
  void answersWhatHappenedToTheWaitingOccurrences() throws IOException {
    when(reconcile.execute()).thenReturn(Uni.createFrom()
        .item(new ReconcileCapacityWaits.Report(0, 0, 0, 0, 0, 0)));
    answerOccurrences(new ReconcileWaitingOccurrences.Report(7, List.of(
        OccurrenceLinesTest
            .outcome(new Handling(Handling.Kind.APPLIED, "card created")),
        OccurrenceLinesTest
            .outcome(new Handling(Handling.Kind.APPLIED, "card created")),
        OccurrenceLinesTest
            .outcome(new Handling(Handling.Kind.REFUSED, "column_locked")),
        OccurrenceLinesTest
            .outcome(new Handling(Handling.Kind.IGNORED, "board not found"))),
        1, 2));

    assertEquals("{\"found\":7,\"created\":2,\"refused\":1,\"dropped\":1,"
        + "\"failed\":1,\"deferred\":2}",
        JSON.readTree(handled()).path("occurrences").toString());
  }

  @Test
  void stopsWhenTheWaitingOccurrencesFail() throws IOException {
    when(reconcile.execute()).thenReturn(Uni.createFrom()
        .item(new ReconcileCapacityWaits.Report(1, 1, 0, 0, 0, 0)));
    when(reconcileOccurrences.execute()).thenReturn(
        Uni.createFrom().failure(new IllegalStateException("fora do ar")));

    assertEquals("{\"found\":1,\"admitted\":1,\"settled\":0,\"expired\":0,"
        + "\"failed\":0,\"deferred\":0,\"stopped\":true}", handled());
  }

  @Test
  void requiresTheReaderAndTheReconcilers() {
    assertThrows(NullPointerException.class,
        () -> new ReconcilerHandler(null, reconcile,
            reconcileOccurrences));
    assertThrows(NullPointerException.class,
        () -> new ReconcilerHandler(JSON, null, reconcileOccurrences));
    assertThrows(NullPointerException.class,
        () -> new ReconcilerHandler(JSON, reconcile, null));
  }
}
