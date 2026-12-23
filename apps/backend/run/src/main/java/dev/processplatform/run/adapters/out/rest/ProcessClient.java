package dev.processplatform.run.adapters.out.rest;

import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.JsonNode;

import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * A leitura de uma versão publicada no {@code process} para validar o mapa do
 * plano. Vai com o {@code Authorization} de quem pediu, e não com a credencial
 * de máquina: quem cria o plano precisa de {@code processes:read}, e o
 * {@code process} recusa com 403 quando não tem.
 */
@RegisterRestClient(configKey = "process")
@RegisterClientHeaders
@Path("/v1/workspaces/{workspaceId}")
public interface ProcessClient {

  @GET
  @Path("/processes/{processId}/versions/{number}")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<VersionDocument> version(
      @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
      @PathParam("workspaceId") String workspaceId,
      @PathParam("processId") String processId,
      @PathParam("number") int number);

  @JsonIgnoreProperties(ignoreUnknown = true)
  record VersionDocument(int number, boolean active, String processName,
      JsonNode document, Integer semantics) {
  }
}
