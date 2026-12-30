package dev.processplatform.integration.adapters.in.rest;

import java.util.LinkedHashMap;
import java.util.Map;

import org.eclipse.microprofile.jwt.JsonWebToken;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.ParameterIn;
import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.integration.core.IntegrationError;
import dev.processplatform.integration.core.application.service.AcceptInboundMessage;
import dev.processplatform.integration.core.domain.model.InboundAcceptance;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.quarkus.security.identity.SecurityIdentity;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * A entrada externa: um sistema de fora envia um evento com o token de máquina
 * da própria integração (ADR 0048, decisão 2). O tenant OIDC desta rota aceita
 * só o escopo de ingestão; a checagem por pedido (integração ativa, workspace e
 * id da rota) fica no caso de uso.
 */
@Path("/v1/workspaces/{workspaceId}/inbound-integrations/{integrationId}/events")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
public class InboundEventsResource {

  static final String INGEST_SCOPE = "process-platform-services/integrations.ingest";

  private static final String REQUEST_ID_HEADER = "X-Request-Id";
  private static final String CLIENT_ID_CLAIM = "client_id";
  private static final String EFFECT = "inbound";
  private static final Logger LOG = Logger
      .getLogger(InboundEventsResource.class);

  private final SecurityIdentity identity;
  private final ObjectMapper json;
  private final AcceptInboundMessage acceptMessage;
  private final JsonWebToken token;
  private final MetricLines metrics = MetricLines.ofThisApplication();

  @Inject
  public InboundEventsResource(SecurityIdentity identity, ObjectMapper json,
      AcceptInboundMessage acceptMessage, JsonWebToken token) {
    this.identity = identity;
    this.json = json;
    this.acceptMessage = acceptMessage;
    this.token = token;
  }

  /**
   * 202 com o recibo da mensagem. A repetição com a mesma {@code Idempotency-Key}
   * e a mesma carga devolve o mesmo recibo, sem criar outra mensagem.
   */
  @POST
  @Consumes(MediaType.APPLICATION_JSON)
  @Operation(operationId = "acceptInboundEvent",
      summary = "Aceita um evento de uma integração de entrada")
  @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = true,
      description = "Identificador do remetente para este evento (1 a 63"
          + " caracteres visíveis, sem espaço). Repetir com a mesma chave e a"
          + " mesma carga devolve o mesmo recibo, por 7 dias.",
      schema = @Schema(maxLength = 63))
  @APIResponse(responseCode = "202",
      description = "Evento aceito, ou repetição idêntica da mesma chave",
      headers = @Header(name = "X-Request-Id",
          description = "Id da requisição, o mesmo do log: o recebido,"
              + " quando tem até 64 letras, números, pontos, hífens ou"
              + " sublinhados, ou um gerado"),
      content = @Content(
          schema = @Schema(implementation = InboundAcceptanceResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Chave ausente ou inválida (invalid_input)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "401",
      description = "Token ausente, expirado ou inválido")
  @APIResponse(responseCode = "403",
      description = "Token sem o escopo de ingestão, ou integração"
          + " desligada, em remoção ou de outro workspace (forbidden)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A chave já foi usada com outra carga"
          + " (idempotency_key_reused)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "Carga recusada pelo tipo do evento"
          + " (inbound_message_invalid), com a lista de campos",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503",
      description = "Falha temporária: ao gravar (sem código de domínio) ou"
          + " a situação do workspace sem resposta"
          + " (workspace_status_unavailable)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  public Uni<Response> accept(@RestPath String workspaceId,
      @RestPath String integrationId,
      @RestHeader(RestHeaders.IDEMPOTENCY_KEY) String idempotencyKey,
      @RestHeader(REQUEST_ID_HEADER) String requestId,
      String rawBody) {
    requireIngestScope();
    String clientId = clientId();
    String senderKey = requiredSenderKey(idempotencyKey);
    return acceptMessage.execute(new AcceptInboundMessage.Command(
        new WorkspaceId(workspaceId), new IntegrationId(integrationId),
        clientId, senderKey, requestId, objectBody(rawBody)))
        .onFailure(InboundEventsResource::isDeletedWorkspace)
        .invoke(() -> refusedDeletedWorkspace(workspaceId))
        .map(acceptance -> accepted(acceptance, requestId));
  }

  private static boolean isDeletedWorkspace(Throwable failure) {
    return failure instanceof IntegrationError refusal
        && refusal.code() == IntegrationError.Code.WORKSPACE_DELETED;
  }

  private void refusedDeletedWorkspace(String workspaceId) {
    LOG.infof("Effect refused: workspace deleted effect=%s workspaceId=%s",
        EFFECT, workspaceId);
    metrics.count(MetricLines.DELETED_WORKSPACE_REFUSALS, 1,
        Map.of("effect", EFFECT));
  }

  private void requireIngestScope() {
    if (!identity.hasRole(INGEST_SCOPE)) {
      throw IntegrationError.forbidden();
    }
  }

  /**
   * WHY: a leitura do corpo é feita aqui, e não pelo Quarkus, para o corpo que
   * não é objeto JSON sair com o envelope do serviço (invalid_input), e não sem
   * corpo.
   */
  private Map<String, Object> objectBody(String raw) {
    if (raw != null) {
      try {
        if (json.readValue(raw, Object.class) instanceof Map<?, ?> object) {
          Map<String, Object> body = new LinkedHashMap<>();
          object.forEach((key, value) -> body.put(String.valueOf(key), value));
          return body;
        }
      } catch (JsonProcessingException malformed) {
        // WHY: a falha de leitura cai na mesma recusa do corpo que não é objeto.
      }
    }
    throw IntegrationError.invalidInput(
        "O corpo da requisição precisa ser um objeto JSON.");
  }

  private String clientId() {
    Object claim = token.getClaim(CLIENT_ID_CLAIM);
    if (!(claim instanceof String clientId) || clientId.isBlank()) {
      throw IntegrationError.forbidden();
    }
    return clientId;
  }

  private static String requiredSenderKey(String header) {
    if (header == null || header.isBlank()) {
      throw IntegrationError.invalidInput(
          "Informe o cabeçalho Idempotency-Key com o id do evento.");
    }
    return header;
  }

  private static Response accepted(InboundAcceptance acceptance,
      String requestId) {
    return Response.status(Response.Status.ACCEPTED)
        .header(REQUEST_ID_HEADER, requestId)
        .entity(new InboundAcceptanceResponse(acceptance.messageId(),
            acceptance.receivedAt()))
        .build();
  }
}
