package dev.processplatform.assistance.adapters.in.rest;

import java.util.Map;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.UriInfo;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.application.service.CancelSuggestion;
import dev.processplatform.assistance.core.application.service.ListOpenSuggestions;
import dev.processplatform.assistance.core.application.service.ReadSuggestion;
import dev.processplatform.assistance.core.application.service.ReadSuggestionParts;
import dev.processplatform.assistance.core.application.service.RequestSuggestion;
import dev.processplatform.assistance.core.application.service.StopSuggestion;
import dev.processplatform.assistance.core.domain.model.CancellationReport;
import dev.processplatform.assistance.core.domain.model.StopReport;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.idempotency.RequestHash;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;

/** Pedir, listar, ler, cancelar e parar sugestões. */
@Path("/v1/workspaces/{workspaceId}/assistance/suggestions")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class SuggestionsResource {

  private static final Logger LOG = Logger
      .getLogger(SuggestionsResource.class);
  private static final String CANCELLATIONS = "SuggestionCancellations";
  private static final String OPEN = "open";

  private final RequestSuggestion requestSuggestion;
  private final ListOpenSuggestions listOpenSuggestions;
  private final ReadSuggestion readSuggestion;
  private final ReadSuggestionParts readSuggestionParts;
  private final CancelSuggestion cancelSuggestion;
  private final StopSuggestion stopSuggestion;
  private final ObjectMapper json;
  private final boolean testAnswers;
  private final MetricLines metrics = MetricLines.ofThisApplication();

  SuggestionsResource(RequestSuggestion requestSuggestion,
      ListOpenSuggestions listOpenSuggestions, ReadSuggestion readSuggestion,
      ReadSuggestionParts readSuggestionParts,
      CancelSuggestion cancelSuggestion, StopSuggestion stopSuggestion,
      ObjectMapper json,
      @ConfigProperty(name = "assistance.test-answers") boolean testAnswers) {
    this.requestSuggestion = requestSuggestion;
    this.listOpenSuggestions = listOpenSuggestions;
    this.readSuggestion = readSuggestion;
    this.readSuggestionParts = readSuggestionParts;
    this.cancelSuggestion = cancelSuggestion;
    this.stopSuggestion = stopSuggestion;
    this.json = json;
    this.testAnswers = testAnswers;
  }

  @APIResponse(responseCode = "202", description = "Pedido aceito",
      content = @Content(
          schema = @Schema(implementation = SuggestionCreatedResponse.class)))
  @APIResponse(responseCode = "400", description = "Pedido inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403",
      description = "Sem permissão ou espaço excluído",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não existe no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Operação desligada, teto de gasto ou chave reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412", description = "O rascunho mudou",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422", description = "Contexto grande demais",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "429", description = "Pedidos demais abertos",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503",
      description = "Fila ou autorização indisponível",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<SuggestionCreatedResponse>> create(
      @RestPath String workspaceId,
      @Parameter(
          required = true) @RestHeader(RestHeaders.IDEMPOTENCY_KEY) String idempotencyKey,
      SuggestionBody body, @Context UriInfo uri) {
    if (body == null) {
      throw AssistanceError.invalidInput("Informe o pedido.");
    }
    return requestSuggestion
        .execute(new RequestSuggestion.Command(new WorkspaceId(workspaceId),
            new IdempotencyKey(idempotencyKey), hashOf(uri, body),
            body.toRequest(), null))
        .map(accepted -> RestResponse.status(RestResponse.Status.ACCEPTED,
            new SuggestionCreatedResponse(accepted.id().value())));
  }

  @APIResponse(responseCode = "200",
      description = "Os pedidos que aguardam resposta",
      content = @Content(
          schema = @Schema(implementation = SuggestionListResponse.class)))
  @APIResponse(responseCode = "400", description = "Filtro inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não existe no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503", description = "Autorização indisponível",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<SuggestionListResponse> list(@RestPath String workspaceId,
      @RestQuery String state, @RestQuery String processId) {
    if (state != null && !OPEN.equals(state)) {
      throw AssistanceError.invalidField("state", "O único valor é open.");
    }
    return listOpenSuggestions
        .execute(new ListOpenSuggestions.Command(new WorkspaceId(workspaceId),
            processId))
        .map(SuggestionListResponse::of);
  }

  @APIResponse(responseCode = "200",
      description = "A sugestão e as partes depois de afterPart",
      content = @Content(
          schema = @Schema(implementation = SuggestionResponse.class)))
  @APIResponse(responseCode = "404", description = "Não existe no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503", description = "Autorização indisponível",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "400", description = "Identificador inválido",
      content = @Content(mediaType = MediaType.APPLICATION_JSON,
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409", description = "Assistência desligada",
      content = @Content(mediaType = MediaType.APPLICATION_JSON,
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{suggestionId}")
  public Uni<SuggestionResponse> read(@RestPath String workspaceId,
      @RestPath String suggestionId, @RestQuery int afterPart) {
    ReadSuggestion.Command asked = new ReadSuggestion.Command(
        new WorkspaceId(workspaceId), new SuggestionId(suggestionId));
    return readSuggestion.execute(asked)
        .flatMap(found -> readSuggestionParts
            .execute(new ReadSuggestionParts.Command(found, afterPart))
            .map(parts -> SuggestionResponse.of(found, parts, testAnswers)));
  }

  @APIResponse(responseCode = "200", description = "Cancelada, ou já encerrada",
      content = @Content(
          schema = @Schema(implementation = SuggestionStateResponse.class)))
  @APIResponse(responseCode = "400", description = "Sem a chave de repetição",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não existe no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503", description = "Autorização indisponível",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{suggestionId}/cancel")
  public Uni<SuggestionStateResponse> cancel(@RestPath String workspaceId,
      @RestPath String suggestionId,
      @Parameter(
          required = true) @RestHeader(RestHeaders.IDEMPOTENCY_KEY) String idempotencyKey) {
    requireKey(idempotencyKey);
    return cancelSuggestion
        .execute(new CancelSuggestion.Command(new WorkspaceId(workspaceId),
            new SuggestionId(suggestionId)))
        .invoke(this::recordCancellation)
        .map(report -> SuggestionStateResponse.of(report.suggestion()));
  }

  @APIResponse(responseCode = "200",
      description = "Parada pedida, ou já encerrada",
      content = @Content(
          schema = @Schema(implementation = SuggestionStateResponse.class)))
  @APIResponse(responseCode = "400", description = "Sem a chave de repetição",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não existe no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503", description = "Autorização indisponível",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{suggestionId}/stop")
  public Uni<SuggestionStateResponse> stop(@RestPath String workspaceId,
      @RestPath String suggestionId,
      @Parameter(
          required = true) @RestHeader(RestHeaders.IDEMPOTENCY_KEY) String idempotencyKey) {
    requireKey(idempotencyKey);
    return stopSuggestion
        .execute(new StopSuggestion.Command(new WorkspaceId(workspaceId),
            new SuggestionId(suggestionId)))
        .invoke(this::recordStop)
        .map(report -> SuggestionStateResponse.of(report.suggestion()));
  }

  /**
   * WHY: cancelar e parar não mudam nada na repetição, e por isso a chave é
   * exigida e conferida, sem recibo.
   */
  private static void requireKey(String header) {
    new IdempotencyKey(header);
  }

  private String hashOf(UriInfo uri, SuggestionBody body) {
    try {
      return RequestHash.of("POST", uri.getPath(),
          json.writeValueAsBytes(body));
    } catch (JsonProcessingException impossible) {
      throw new IllegalStateException(impossible);
    }
  }

  private void recordCancellation(CancellationReport report) {
    if (report.cancelledBy() == null) {
      return;
    }
    count("cancel", report.suggestion());
    if (report.cancelledByAnotherPerson()) {
      LOG.infof("Suggestion %s cancelled by %s",
          report.suggestion().id().value(), report.cancelledBy().value());
    }
  }

  private void recordStop(StopReport report) {
    if (report.stoppedBy() == null) {
      return;
    }
    count("stop", report.suggestion());
    if (report.stoppedByAnotherPerson()) {
      LOG.infof("Suggestion %s stopped by %s",
          report.suggestion().id().value(), report.stoppedBy().value());
    }
  }

  private void count(String action, Suggestion suggestion) {
    String stage = suggestion.attempts() == 0 ? "queued" : "answering";
    metrics.count(CANCELLATIONS, 1, Map.of("Stage", stage, "Action", action));
  }
}
