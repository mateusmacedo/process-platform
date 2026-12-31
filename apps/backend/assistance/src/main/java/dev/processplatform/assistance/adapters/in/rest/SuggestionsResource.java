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
import dev.processplatform.assistance.core.application.service.ResolveSuggestion;
import dev.processplatform.assistance.core.application.service.StopSuggestion;
import dev.processplatform.assistance.core.domain.model.FillSource;
import dev.processplatform.assistance.core.domain.model.SuggestionMaterial;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.CancellationReport;
import dev.processplatform.assistance.core.domain.model.ResolutionReport;
import dev.processplatform.assistance.core.domain.model.StopReport;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.ValidationTally;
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

  private static final String PROVIDERS = "providers";
  private static final Logger LOG = Logger
      .getLogger(SuggestionsResource.class);
  private static final String CANCELLATIONS = "SuggestionCancellations";
  private static final String FILL_SOURCES = "FillContextSources";
  private static final String FILL_OMITTED = "FillContextOmittedData";
  private static final String FILL_LINE = "fill_context suggestionId=%s"
      + " intent=%s sources=%d card_sources=%d omitted=%d";
  private static final String RESOLUTIONS = "SuggestionResolutions";
  private static final String OPEN = "open";

  /** As leituras das sugestões: as abertas, uma e as partes dela. */
  public record Reads(ListOpenSuggestions open, ReadSuggestion one,
      ReadSuggestionParts parts) {
  }

  private final RequestSuggestion requestSuggestion;
  private final Reads reads;
  private final CancelSuggestion cancelSuggestion;
  private final StopSuggestion stopSuggestion;
  private final ResolveSuggestion resolveSuggestion;
  private final ObjectMapper json;
  private final boolean testAnswers;
  private final MetricLines metrics = MetricLines.ofThisApplication();

  SuggestionsResource(RequestSuggestion requestSuggestion, Reads reads,
      CancelSuggestion cancelSuggestion, StopSuggestion stopSuggestion,
      ResolveSuggestion resolveSuggestion, ObjectMapper json,
      @ConfigProperty(name = "assistance.inference") String inference) {
    this.requestSuggestion = requestSuggestion;
    this.reads = reads;
    this.cancelSuggestion = cancelSuggestion;
    this.stopSuggestion = stopSuggestion;
    this.resolveSuggestion = resolveSuggestion;
    this.json = json;
    this.testAnswers = !PROVIDERS.equals(inference);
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
      description = "Fila, autorização ou leitura do contexto indisponível",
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
            body.toRequest(), body.editingDesign()))
        .invoke(this::recordFillContext)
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
    return reads.open()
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
    return reads.one().execute(asked)
        .flatMap(found -> reads.parts()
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

  @APIResponse(responseCode = "204", description = "Desfecho registrado")
  @APIResponse(responseCode = "400", description = "Pedido inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não existe no espaço",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409", description = "Já há outro desfecho",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503", description = "Autorização indisponível",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Só quem pediu registra",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/{suggestionId}/resolution")
  public Uni<Void> resolve(@RestPath String workspaceId,
      @RestPath String suggestionId,
      @Parameter(
          required = true) @RestHeader(RestHeaders.IDEMPOTENCY_KEY) String idempotencyKey,
      ResolutionBody body) {
    requireKey(idempotencyKey);
    if (body == null) {
      throw AssistanceError.invalidInput("Informe o desfecho.");
    }
    return resolveSuggestion
        .execute(body.toCommand(workspaceId, suggestionId))
        .invoke(this::recordResolution)
        .onFailure(SuggestionsResource::isResolutionConflict)
        .invoke(() -> LOG.warnf("Suggestion %s already has another resolution",
            suggestionId))
        .replaceWithVoid();
  }

  /**
   * WHY: cancelar, parar e registrar o desfecho não mudam nada na repetição, e
   * por isso a chave é exigida e conferida, sem recibo.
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

  private static boolean isResolutionConflict(Throwable failure) {
    return failure instanceof AssistanceError error
        && error.code() == AssistanceError.Code.RESOLUTION_CONFLICT;
  }

  /** Quanto contexto o pedido de preenchimento juntou, sem o texto dele. */
  private void recordFillContext(Suggestion accepted) {
    SuggestionMaterial material = accepted.material();
    if (accepted.intent() != SuggestionIntent.FILL_FIELD || material == null) {
      return;
    }
    int sources = material.sources().size();
    Map<String, String> intent = Map.of("intent", accepted.intent().value());
    long ofTheCard = material.sources().stream()
        .filter(source -> source.kind() == FillSource.Kind.CARD).count();
    LOG.infof(FILL_LINE, accepted.id().value(), accepted.intent().value(),
        sources, ofTheCard, material.omitted());
    metrics.count(FILL_SOURCES, sources, intent);
    metrics.count(FILL_OMITTED, material.omitted(), intent);
  }

  private void recordResolution(ResolutionReport report) {
    String suggestion = report.suggestion().value();
    if (!report.recorded()) {
      LOG.infof("Suggestion %s resolution repeated", suggestion);
      return;
    }
    String intent = report.intent().value();
    String resolution = report.resolution().value();
    LOG.infof("suggestion_resolved suggestionId=%s intent=%s resolution=%s%s",
        suggestion, intent, resolution, countsOf(report.validation()));
    metrics.count(RESOLUTIONS, 1,
        Map.of("intent", intent, "resolution", resolution));
  }

  private static String countsOf(ValidationTally validation) {
    return validation == null
        ? ""
        : " validationErrors=" + validation.errors() + " validationWarnings="
            + validation.warnings();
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
