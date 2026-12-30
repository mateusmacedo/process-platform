package dev.processplatform.machine.client;

import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import io.quarkus.oidc.client.filter.OidcClientFilter;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;

/**
 * A situação de um workspace no {@code access}, com o token de máquina do
 * serviço: 204 no ativo e 404 {@code not_found} no excluído (ADR 0046).
 */
@RegisterRestClient(configKey = "access-status")
@OidcClientFilter
public interface WorkspaceStatusClient {

  @GET
  @Path("/workspaces/{workspaceId}/status")
  Uni<Void> status(@PathParam("workspaceId") String workspaceId,
      @HeaderParam("X-Request-Id") String requestId);
}
