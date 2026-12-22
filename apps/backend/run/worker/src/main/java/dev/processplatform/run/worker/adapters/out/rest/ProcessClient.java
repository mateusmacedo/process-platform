package dev.processplatform.run.worker.adapters.out.rest;

import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import io.quarkus.oidc.client.filter.OidcClientFilter;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * A leitura de uma versão publicada e de uma conexão do espaço no
 * {@code process}, com o token de máquina do {@code run}, que o cliente OIDC
 * pede ao provedor e renova perto de vencer (ADR 0033); o {@code process}
 * aceita esse token só nessas leituras (ADR 0044).
 */
@RegisterRestClient(configKey = "process")
@OidcClientFilter
@Path("/v1/workspaces/{workspaceId}")
public interface ProcessClient {

  @GET
  @Path("/processes/{processId}/versions/{number}")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<VersionDocument> version(@PathParam("workspaceId") String workspaceId,
      @PathParam("processId") String processId,
      @PathParam("number") int number);

  @GET
  @Path("/connections/{connectionId}")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<ConnectionDocument> connection(
      @PathParam("workspaceId") String workspaceId,
      @PathParam("connectionId") String connectionId);
}
