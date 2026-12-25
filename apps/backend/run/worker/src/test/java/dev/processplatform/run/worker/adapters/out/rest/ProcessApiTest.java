package dev.processplatform.run.worker.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;
import io.vertx.core.Vertx;
import jakarta.ws.rs.WebApplicationException;

class ProcessApiTest {

  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("ws-1");
  // NOTE: sem trace em andamento, o cliente não chega a usar o Vert.x.
  private static final Vertx UNTRACED = null;

  private final FakeProcess process = new FakeProcess();
  private final ProcessApi api = new ProcessApi(process, UNTRACED);

  @Test
  void answersThePublishedVersionWithTheNameAndWhetherItStillStarts() {
    process.publish("ws-1", "p-buy", FakeProcess.version(2, false,
        new ObjectMapper().createObjectNode()));

    PublishedVersion found = api
        .find(WORKSPACE, new ProcessRef("p-buy", 2), "corr-1").await()
        .atMost(WAIT);

    assertEquals(new PublishedVersion(new ProcessRef("p-buy", 2), "Compras",
        false), found);
  }

  @Test
  void answersNothingForAVersionThatDoesNotExist() {
    assertNull(api.find(WORKSPACE, new ProcessRef("p-buy", 9), "corr-1")
        .await().atMost(WAIT));
  }

  @Test
  void letsAnotherFailureOfTheProcessThrough() {
    process.goDown();
    ProcessApi unreachable = new ProcessApi(new UnreachableProcess(),
        UNTRACED);
    UniAwait<VersionDocument> fromTheDownProcess = api
        .document("ws-1", "p-buy", 1, "corr-1").await();
    UniAwait<VersionDocument> fromNowhere = unreachable
        .document("ws-1", "p-buy", 1, "corr-1").await();

    assertThrows(WebApplicationException.class,
        () -> fromTheDownProcess.atMost(WAIT));
    assertThrows(IllegalStateException.class, () -> fromNowhere.atMost(WAIT));
  }

  @Test
  void answersTheConnectionOfTheWorkspace() {
    ConnectionDocument erp = new ConnectionDocument("c-erp", "ERP", "http",
        "https://erp.example.com", 5, "Idempotency-Key", null, false, 60,
        List.of());
    process.connect("ws-1", erp);

    assertEquals(erp, api.connection("ws-1", "c-erp", "corr-1").await()
        .atMost(WAIT));
    assertNull(api.connection("ws-2", "c-erp", "corr-1").await()
        .atMost(WAIT));
  }

  @Test
  void sendsTheCorrelationOfTheOperationAsTheRequestIdOfEachRead() {
    api.find(WORKSPACE, new ProcessRef("p-buy", 2), "corr-1").await()
        .atMost(WAIT);
    api.document("ws-1", "p-buy", 2, "corr-2").await().atMost(WAIT);
    api.connection("ws-1", "c-erp", "corr-3").await().atMost(WAIT);

    assertEquals(List.of("corr-1", "corr-2", "corr-3"),
        process.requestIds());
  }

  @Test
  void letsAnotherFailureOfTheConnectionReadThrough() {
    process.goDown();
    UniAwait<ConnectionDocument> fromTheDownProcess = api
        .connection("ws-1", "c-erp", "corr-1").await();
    UniAwait<ConnectionDocument> fromNowhere = new ProcessApi(
        new UnreachableProcess(), UNTRACED)
        .connection("ws-1", "c-erp", "corr-1").await();

    assertThrows(WebApplicationException.class,
        () -> fromTheDownProcess.atMost(WAIT));
    assertThrows(IllegalStateException.class, () -> fromNowhere.atMost(WAIT));
  }

  /** O {@code process} sem rede: toda leitura falha com outro erro. */
  private static final class UnreachableProcess implements ProcessClient {

    @Override
    public Uni<VersionDocument> version(String workspaceId, String processId,
        int number, String requestId) {
      return Uni.createFrom().failure(new IllegalStateException("sem rede"));
    }

    @Override
    public Uni<ConnectionDocument> connection(String workspaceId,
        String connectionId, String requestId) {
      return Uni.createFrom().failure(new IllegalStateException("sem rede"));
    }
  }
}
