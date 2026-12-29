package dev.processplatform.run.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.MigrationError;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;

class ProcessGraphsAdapterTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final ProcessRef VERSION = new ProcessRef("p-buy", 1);

  private static ProcessGraphsAdapter adapter(ProcessClient client) {
    JsonWebToken token = mock(JsonWebToken.class);
    when(token.getRawToken()).thenReturn("token-ana");
    return new ProcessGraphsAdapter(client, token);
  }

  private static ProcessClient answering(
      Uni<ProcessClient.VersionDocument> answer) {
    ProcessClient client = mock(ProcessClient.class);
    when(client.version(anyString(), anyString(), anyString(), anyInt()))
        .thenReturn(answer);
    return client;
  }

  @Test
  void aVersionThatDoesNotExistIsEmpty() {
    ProcessClient client = answering(Uni.createFrom().failure(
        new WebApplicationException(Response.status(404).build())));

    Optional<?> found = adapter(client).find(WORKSPACE, VERSION)
        .await().indefinitely();

    assertEquals(Optional.empty(), found);
  }

  @Test
  void aRefusedReadIsForbiddenForTheRequest() {
    ProcessClient client = answering(Uni.createFrom().failure(
        new WebApplicationException(Response.status(403).build())));

    UniAwait<?> reading = adapter(client).find(WORKSPACE, VERSION).await();

    RunError refused = assertThrows(RunError.class, reading::indefinitely);

    assertEquals("forbidden", refused.code().value());
  }

  @Test
  void anOtherFailureGoesThroughAsItIs() {
    ProcessClient client = answering(Uni.createFrom().failure(
        new IllegalStateException("process fora do ar")));

    UniAwait<?> reading = adapter(client).find(WORKSPACE, VERSION).await();

    IllegalStateException failure = assertThrows(IllegalStateException.class,
        reading::indefinitely);

    assertEquals("process fora do ar", failure.getMessage());
  }

  @Test
  void anUnreadableDocumentIsAPlanError() throws Exception {
    ObjectMapper json = new ObjectMapper();
    ProcessClient.VersionDocument unreadable = new ProcessClient.VersionDocument(
        1, true, "Compras", json.readTree("{}"), null);
    ProcessClient client = answering(Uni.createFrom().item(unreadable));

    UniAwait<?> reading = adapter(client).find(WORKSPACE, VERSION).await();

    MigrationError refused = assertThrows(MigrationError.class,
        reading::indefinitely);

    assertEquals(MigrationError.Code.PLAN_INVALID, refused.code());
  }
}
