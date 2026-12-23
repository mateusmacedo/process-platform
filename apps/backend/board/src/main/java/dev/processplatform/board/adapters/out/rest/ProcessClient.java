package dev.processplatform.board.adapters.out.rest;

import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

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
 * A consulta do board ao {@code process}: a versão publicada de um processo,
 * com o documento do desenho dela, de onde saem os marcos. Só os campos que o
 * board usa; o resto da resposta é ignorado.
 */
@RegisterRestClient(configKey = "process")
@RegisterClientHeaders
public interface ProcessClient {

  @GET
  @Path("/v1/workspaces/{workspaceId}/processes/{processId}/versions/{number}")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Version> version(
      @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
      @PathParam("workspaceId") String workspaceId,
      @PathParam("processId") String processId,
      @PathParam("number") int number);

  /** NOTE: {@code active} falso é a versão desativada para novos inícios. */
  record Version(int number, boolean active, JsonNode document) {
  }
}
