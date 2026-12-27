package dev.processplatform.run.worker.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.document.GraphDocument;
import dev.processplatform.process.graph.domain.model.Semantics;
import dev.processplatform.process.graph.domain.model.StartGraphs;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.StartableProcess;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.groups.UniAwait;
import io.vertx.core.Vertx;
import jakarta.ws.rs.WebApplicationException;

/** A versão que um evento inicia, lida do {@code process}. */
class StartableProcessDocumentsTest {

  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("ws-1");
  private static final JsonNode DOCUMENT = GraphDocument
      .newDocument(StartGraphs.alternatives(StartGraphs.byCycle("t", "R/P1D")));
  // NOTE: sem trace em andamento, o cliente não chega a usar o Vert.x.
  private static final Vertx UNTRACED = null;

  private final FakeProcess process = new FakeProcess();
  private final StartableProcessDocuments documents = new StartableProcessDocuments(
      new ProcessApi(process, UNTRACED));

  private UniAwait<Optional<StartableProcess>> find(int version) {
    return documents.find(WORKSPACE, new ProcessRef("p-buy", version), "corr-1")
        .await();
  }

  @Test
  void theVersionComesWithItsNameItsDrawingAndItsSemantics() {
    process.publish("ws-1", "p-buy", FakeProcess.version(2, true, DOCUMENT,
        Semantics.CURRENT.number()));

    StartableProcess found = find(2).atMost(WAIT).orElseThrow();

    assertEquals("Compras", found.name());
    assertTrue(found.active());
    assertEquals(GraphDocument.read(DOCUMENT).graph(), found.graph());
    assertEquals(Semantics.CURRENT, found.semantics());
    assertEquals(List.of("corr-1"), process.requestIds());
  }

  @Test
  void theInactiveVersionOfBeforeTheSemanticsFollowsTheFirstOne() {
    process.publish("ws-1", "p-buy", FakeProcess.version(1, false, DOCUMENT));

    StartableProcess found = find(1).atMost(WAIT).orElseThrow();

    assertFalse(found.active());
    assertEquals(Semantics.of(null), found.semantics());
  }

  @Test
  void theVersionThatDoesNotExistIsEmpty() {
    assertEquals(Optional.empty(), find(9).atMost(WAIT));
  }

  @Test
  void anotherFailureOfTheReadGoesThrough() {
    process.goDown();
    UniAwait<Optional<StartableProcess>> read = find(2);

    assertThrows(WebApplicationException.class, () -> read.atMost(WAIT));
  }
}
