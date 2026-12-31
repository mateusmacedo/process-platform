package dev.processplatform.assistance.adapters.out.rest;

import java.util.List;
import java.util.Map;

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

/** As execuções, no serviço dono delas. */
@RegisterRestClient(configKey = "run")
@RegisterClientHeaders
@Path("/v1/workspaces/{workspaceId}")
public interface RunClient {

  @GET
  @Path("/cards/{cardId}/runs")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Runs> ofCard(
      @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
      @PathParam("workspaceId") String workspaceId,
      @PathParam("cardId") String cardId,
      @QueryParam("cursor") String cursor);

  @GET
  @Path("/runs/{runId}")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Run> run(
      @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
      @PathParam("workspaceId") String workspaceId,
      @PathParam("runId") String runId);

  @GET
  @Path("/runs/{runId}/timeline")
  @Produces(MediaType.APPLICATION_JSON)
  Uni<Timeline> timeline(
      @HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
      @PathParam("workspaceId") String workspaceId,
      @PathParam("runId") String runId,
      @QueryParam("cursor") String cursor);

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Runs(List<RunId> items, String nextCursor) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record RunId(String runId) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Run(String runId, String cardId, String processId,
      int processVersion, List<Activation> activations, StepStates stepStates,
      Map<String, StepData> data, Start start, Closing closing,
      String parentRunId, String migratedFrom) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Activation(String activationId, String taskId, String step,
      String stepName, String waiting, String incidentId, String childRunId) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record StepStates(List<String> takenExits) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record StepData(Map<String, Object> values, String exit, String note,
      Map<String, Object> inputs, List<String> uncheckedFields) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Start(String step, String stepName) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Closing(String cause, String reason, String closedAt) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Timeline(List<Entry> items, String nextCursor) {
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Entry(String eventId, String type, String occurredAt, String actor,
      JsonNode body) {
  }
}
