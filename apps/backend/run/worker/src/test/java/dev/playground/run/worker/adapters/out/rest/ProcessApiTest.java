package dev.playground.run.worker.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.playground.run.core.domain.model.ProcessRef;
import dev.playground.run.core.domain.model.PublishedVersion;
import dev.playground.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;
import jakarta.ws.rs.WebApplicationException;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class ProcessApiTest {

  private static final Duration WAIT = Duration.ofSeconds(5);
  private static final WorkspaceId WORKSPACE = new WorkspaceId("ws-1");

  private final FakeProcess process = new FakeProcess();
  private final ProcessApi api = new ProcessApi(process);

  @Test
  void answersThePublishedVersionWithTheNameAndWhetherItStillStarts() {
    process.publish("ws-1", "p-buy", FakeProcess.version(2, false,
        new ObjectMapper().createObjectNode()));

    PublishedVersion found = api
        .find(WORKSPACE, new ProcessRef("p-buy", 2)).await().atMost(WAIT);

    assertEquals(new PublishedVersion(new ProcessRef("p-buy", 2), "Compras",
        false), found);
  }

  @Test
  void answersNothingForAVersionThatDoesNotExist() {
    assertNull(api.find(WORKSPACE, new ProcessRef("p-buy", 9)).await()
        .atMost(WAIT));
  }

  @Test
  void letsAnotherFailureOfTheProcessThrough() {
    process.goDown();
    ProcessApi unreachable = new ProcessApi((workspace, id, number) -> Uni
        .createFrom().failure(new IllegalStateException("sem rede")));
    UniAwait<VersionDocument> fromTheDownProcess = api
        .document("ws-1", "p-buy", 1).await();
    UniAwait<VersionDocument> fromNowhere = unreachable
        .document("ws-1", "p-buy", 1).await();

    assertThrows(WebApplicationException.class,
        () -> fromTheDownProcess.atMost(WAIT));
    assertThrows(IllegalStateException.class, () -> fromNowhere.atMost(WAIT));
  }
}
