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
import com.fasterxml.jackson.databind.JsonNode;

import io.smallrye.mutiny.Uni;

/** O rascunho e as versões de um processo, no serviço dono dele. */
@RegisterRestClient(configKey = "process")
@RegisterClientHeaders
@Path("/v1/workspaces/{workspaceId}")
public interface ProcessClient {

  @GET
  @Path("/processes/{processId}/draft")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Draft> draft(
      @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
      @PathParam("workspaceId") String workspaceId,
      @PathParam("processId") String processId);

  @GET
  @Path("/processes/{processId}/versions/{number}")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Version> version(
      @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
      @PathParam("workspaceId") String workspaceId,
      @PathParam("processId") String processId,
      @PathParam("number") int number);

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Version(JsonNode document) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Draft(Revision revision, JsonNode document) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Revision(long number) {
  }
}
