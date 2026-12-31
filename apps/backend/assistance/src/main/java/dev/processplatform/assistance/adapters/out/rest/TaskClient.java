package dev.processplatform.assistance.adapters.out.rest;

import java.util.List;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

import org.eclipse.microprofile.rest.client.annotation.RegisterClientHeaders;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import io.smallrye.mutiny.Uni;

/** As tarefas, no serviço dono delas. */
@RegisterRestClient(configKey = "task")
@RegisterClientHeaders
@Path("/v1/workspaces/{workspaceId}")
public interface TaskClient {

  @GET
  @Path("/tasks/{taskId}")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Task> task(
      @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
      @PathParam("workspaceId") String workspaceId,
      @PathParam("taskId") String taskId);

  @GET
  @Path("/tasks")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Tasks> tasks(
      @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
      @PathParam("workspaceId") String workspaceId,
      @QueryParam("state") String state,
      @QueryParam("boardId") String boardId,
      @QueryParam("cursor") String cursor);

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Tasks(List<Task> items, String nextCursor) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Task(String taskId, String cardId, String runId, String step,
      String stepName, String state, boolean eligible,
      List<Candidate> candidates, Claim claim) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Candidate(String kind, String id) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Claim(String personId) {
  }
}
