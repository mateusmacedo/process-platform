package dev.processplatform.assistance.adapters.out.rest;

import java.util.List;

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

/** O rascunho, as versões e o catálogo de atividades, no serviço dono. */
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

  @GET
  @Path("/activity-types")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<ActivityTypes> activityTypes(
      @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
      @PathParam("workspaceId") String workspaceId);

  @JsonIgnoreProperties(ignoreUnknown = true)
  record ActivityTypes(List<ActivityType> items) {
  }

  /** NOTE: o {@code input} é o JSON Schema da entrada da atividade. */
  @JsonIgnoreProperties(ignoreUnknown = true)
  record ActivityType(String name, int version, String title,
      String description, JsonNode input, String contract) {
  }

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
