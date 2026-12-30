package dev.processplatform.field.check.client;

import java.util.List;

import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import io.quarkus.oidc.client.filter.OidcClientFilter;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * A conferência de campo do {@code activity-worker} (ADR 0054), com o token de
 * máquina de quem chama.
 *
 * <p>
 * INVARIANT: o pedido leva o id da conexão, nunca o destino dela.
 */
@RegisterRestClient(configKey = "activity-worker")
@RegisterClientHeaders
@OidcClientFilter
@Path("/v1/workspaces/{workspaceId}")
public interface ActivityWorkerClient {

  @POST
  @Path("/field-checks")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Reply> check(@PathParam("workspaceId") String workspaceId, Body body);

  @POST
  @Path("/field-check-batches")
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  Uni<BatchReply> checkBatch(@PathParam("workspaceId") String workspaceId,
      BatchBody body);

  record BatchBody(String personId, String purpose, List<Item> items) {
  }

  record Item(String connectionId, String path, String value) {
  }

  record BatchReply(List<Reply> results) {
  }

  record Body(String connectionId, String path, String value, String personId,
      String purpose) {
  }

  record Reply(String result) {
  }
}
