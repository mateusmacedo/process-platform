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
import com.fasterxml.jackson.databind.JsonNode;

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

  /** A mesma tarefa, com o que o preenchimento de um campo usa. */
  @GET
  @Path("/tasks/{taskId}")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Form> form(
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
  record Form(String taskId, String cardId, String stepName, String state,
      boolean eligible, Claim claim, String dueAt, String instructions,
      String expectedResult, String description, List<Field> fields,
      ProcessData processData) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Field(String id, String label, String type) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record ProcessData(List<DataField> inputs, List<DataStep> steps,
      int omittedFields) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record DataStep(List<DataField> fields) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record DataField(String label, String type, JsonNode value) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Candidate(String kind, String id) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Claim(String personId) {
  }
}
