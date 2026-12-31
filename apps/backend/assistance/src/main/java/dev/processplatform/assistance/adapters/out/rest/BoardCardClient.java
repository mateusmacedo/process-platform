package dev.processplatform.assistance.adapters.out.rest;

import java.util.Map;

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
import com.fasterxml.jackson.databind.JsonNode;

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

  /** O mesmo cartão, com o que o preenchimento de um campo usa. */
  @GET
  @Path("/cards/{cardId}")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Content> content(
      @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
      @PathParam("workspaceId") String workspaceId,
      @PathParam("cardId") String cardId);

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Content(String id, String title, String description,
      Map<String, JsonNode> fields) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Card(String id, String boardId, String columnId, String typeId) {
  }
}
