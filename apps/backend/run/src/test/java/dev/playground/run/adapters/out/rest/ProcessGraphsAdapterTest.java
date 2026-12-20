package dev.playground.run.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.playground.run.core.RunError;
import dev.playground.run.core.domain.model.MigrationError;
import dev.playground.run.core.domain.model.ProcessRef;
import dev.playground.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;
import io.smallrye.mutiny.groups.UniAwait;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.Response;
import java.util.Optional;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.Test;

class ProcessGraphsAdapterTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final ProcessRef VERSION = new ProcessRef("p-buy", 1);

  private static ProcessGraphsAdapter adapter(ProcessClient client) {
    JsonWebToken token = mock(JsonWebToken.class);
    when(token.getRawToken()).thenReturn("token-ana");
    return new ProcessGraphsAdapter(client, token);
  }

  private static ProcessClient answering(
      Uni<ProcessClient.VersionDocument> answer)
      throws Exception {
    ProcessClient client = mock(ProcessClient.class);
    when(client.version(anyString(), anyString(), anyString(), anyInt()))
        .thenReturn(answer);
    return client;
  }

  @Test
  void aVersionThatDoesNotExistIsEmpty() throws Exception {
    ProcessClient client = answering(Uni.createFrom().failure(
        new WebApplicationException(Response.status(404).build())));

    Optional<?> found = adapter(client).find(WORKSPACE, VERSION)
        .await().indefinitely();

    assertEquals(Optional.empty(), found);
  }

  @Test
  void aRefusedReadIsForbiddenForTheRequest() throws Exception {
    ProcessClient client = answering(Uni.createFrom().failure(
        new WebApplicationException(Response.status(403).build())));

    RunError refused = assertThrows(RunError.class,
        () -> adapter(client).find(WORKSPACE, VERSION).await().indefinitely());

    assertEquals("forbidden", refused.code().value());
  }

  @Test
  void anOtherFailureGoesThroughAsItIs() throws Exception {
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

    MigrationError refused = assertThrows(MigrationError.class,
        () -> adapter(client).find(WORKSPACE, VERSION).await().indefinitely());

    assertEquals(MigrationError.Code.PLAN_INVALID, refused.code());
  }
}
