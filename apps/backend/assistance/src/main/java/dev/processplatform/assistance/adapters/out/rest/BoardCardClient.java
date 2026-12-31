package dev.processplatform.assistance.adapters.out.rest;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import io.smallrye.mutiny.Uni;

/** O cartão, no serviço dono dele. */
@RegisterRestClient(configKey = "board")
@RegisterClientHeaders
@Path("/v1/workspaces/{workspaceId}")
public interface BoardCardClient {

  @GET
  @Path("/cards/{cardId}")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Card> card(
      @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
      @PathParam("workspaceId") String workspaceId,
      @PathParam("cardId") String cardId);

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Card(String id, String boardId, String columnId, String typeId) {
  }
}
