package dev.processplatform.run.worker.adapters.out.rest;

import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import io.quarkus.oidc.client.filter.OidcClientFilter;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * A consulta ao diretório do workspace no {@code access}, com o token de
 * máquina do {@code run} (ADR 0033), que o {@code access} aceita só aqui.
 *
 * <p>
 * WHY: é um {@code POST} porque o e-mail da pessoa vai no corpo: no caminho,
 * ele sairia no trace e no log do gateway.
 */
@RegisterRestClient(configKey = "access")
@OidcClientFilter
@Path("/workspaces/{workspaceId}/directory-resolutions")
public interface AccessClient {

  @POST
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  Uni<DirectoryResolutions> resolve(
      @PathParam("workspaceId") String workspaceId,
      DirectoryReferences references,
      @HeaderParam(ProcessClient.REQUEST_ID) String requestId);
}
