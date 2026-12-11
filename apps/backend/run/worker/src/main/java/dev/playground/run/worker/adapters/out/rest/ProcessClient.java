package dev.playground.run.worker.adapters.out.rest;

import io.quarkus.oidc.client.filter.OidcClientFilter;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

/**
 * A leitura de uma versão publicada no {@code process}, com o token de
 * máquina do {@code run}, que o cliente OIDC pede ao provedor e renova perto
 * de vencer (ADR 0033); o {@code process} aceita esse token só na leitura de
 * versões.
 */
@RegisterRestClient(configKey = "process")
@OidcClientFilter
@Path("/v1/workspaces/{workspaceId}/processes/{processId}/versions")
public interface ProcessClient {

  @GET
  @Path("/{number}")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<VersionDocument> version(@PathParam("workspaceId") String workspaceId,
      @PathParam("processId") String processId,
      @PathParam("number") int number);
}
