package dev.processplatform.integration.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.integration.config.IntegrationConfig;
import dev.processplatform.integration.core.application.service.ChangeInboundIntegration;
import dev.processplatform.integration.core.application.service.CreateInboundIntegration;
import dev.processplatform.integration.core.application.service.ListInboundIntegrations;
import dev.processplatform.integration.core.application.service.ListInboundReceptions;
import dev.processplatform.integration.core.application.service.RemoveInboundIntegration;
import dev.processplatform.integration.core.domain.model.InboundKind;
import dev.processplatform.integration.core.domain.model.IntegrationId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * As integrações de entrada do workspace, administradas por quem tem
 * {@code workspace:manage}. A criação devolve o segredo do app client uma vez;
 * alterar, revogar e ler as recepções seguem a mesma permissão (ADR 0048).
 */
@Path("/v1/workspaces/{workspaceId}/inbound-integrations")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class InboundIntegrationsResource {

  /** WHY: o caminho de token é o do Cognito, o mesmo que a prova do Floci usa. */
  private static final String TOKEN_PATH = "/oauth2/token";

  private final IntegrationConfig config;
  private final ListInboundIntegrations listIntegrations;
  private final CreateInboundIntegration createIntegration;
  private final ChangeInboundIntegration changeIntegration;
  private final RemoveInboundIntegration removeIntegration;
  private final ListInboundReceptions listReceptions;

  InboundIntegrationsResource(IntegrationConfig config,
      ListInboundIntegrations listIntegrations,
      CreateInboundIntegration createIntegration,
      ChangeInboundIntegration changeIntegration,
      RemoveInboundIntegration removeIntegration,
      ListInboundReceptions listReceptions) {
    this.config = config;
    this.listIntegrations = listIntegrations;
    this.createIntegration = createIntegration;
    this.changeIntegration = changeIntegration;
    this.removeIntegration = removeIntegration;
    this.listReceptions = listReceptions;
  }

  @GET
  @APIResponse(responseCode = "200", description = "Lista",
      content = @Content(
          schema = @Schema(implementation = InboundIntegrationsResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  public Uni<InboundIntegrationsResponse> list(@RestPath String workspaceId) {
    return listIntegrations.execute(new WorkspaceId(workspaceId))
        .map(found -> new InboundIntegrationsResponse(found.stream()
            .map(integration -> InboundIntegrationResponse.of(integration,
                config.ingestScope(), null, null))
            .toList()));
  }

  /**
   * 201 com o segredo e o endereço de token, uma vez; a repetição não os devolve.
   */
  @POST
  @Consumes(MediaType.APPLICATION_JSON)
  @APIResponse(responseCode = "201", headers = {@Header(ref = RestHeaders.ETAG),
      @Header(ref = RestHeaders.LOCATION)},
      description = "Integração criada; o segredo e o endereço de token saem"
          + " só nesta resposta, e a repetição com a mesma chave não os devolve",
      content = @Content(
          schema = @Schema(implementation = InboundIntegrationResponse.class)))
  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A chave já foi usada com outro pedido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "Campos recusados (inbound_integration_invalid) ou"
          + " limite atingido (inbound_integration_limit_reached)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503",
      description = "O provedor de identidade não respondeu"
          + " (identity_provider_unavailable)"
          + " ou o access não deu as permissões (access_unavailable)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  public Uni<Response> create(@RestPath String workspaceId,
      @Parameter(
          required = true) @RestHeader(RestHeaders.IDEMPOTENCY_KEY) String idempotencyKey,
      @Valid @NotNull CreateInboundIntegrationRequest request) {
    WorkspaceId workspace = new WorkspaceId(workspaceId);
    InboundTargetRequest target = request.target();
    return RefusedWrites
        .observed(
            createIntegration.execute(new CreateInboundIntegration.Command(
                workspace, RestHeaders.idempotencyKey(idempotencyKey),
                request.name(),
                InboundKind.valueOf(request.kind()),
                target == null ? null : target.boardId(),
                target == null ? null : target.columnId(),
                enabledOrDefault(request))),
            "inbound_integration", workspaceId)
        .map(created -> {
          String secret = created.clientSecret();
          String tokenUrl = secret == null ? null : tokenUrl();
          InboundIntegrationResponse body = InboundIntegrationResponse.of(
              created.integration(), config.ingestScope(), tokenUrl, secret);
          return Response.status(Response.Status.CREATED)
              .header(RestHeaders.LOCATION,
                  location(workspace, created.integration().id()))
              .header(RestHeaders.ETAG,
                  RestHeaders.revisionEtag(created.integration().revision()))
              .entity(body)
              .build();
        });
  }

  @PATCH
  @Path("/{integrationId}")
  @Consumes(MediaType.APPLICATION_JSON)
  @APIResponse(responseCode = "200", headers = @Header(ref = RestHeaders.ETAG),
      description = "Integração alterada, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = InboundIntegrationResponse.class)))
  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Chave reusada ou integração em remoção",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412", description = "Revisão velha",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "Campos recusados (inbound_integration_invalid)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  public Uni<Response> change(@RestPath String workspaceId,
      @RestPath String integrationId,
      @RestHeader(RestHeaders.IF_MATCH) String ifMatch,
      @Parameter(
          required = true) @RestHeader(RestHeaders.IDEMPOTENCY_KEY) String idempotencyKey,
      @Valid @NotNull ChangeInboundIntegrationRequest request) {
    long expected = RestHeaders.revision(ifMatch);
    return RefusedWrites
        .observed(
            changeIntegration.execute(new ChangeInboundIntegration.Command(
                new WorkspaceId(workspaceId), new IntegrationId(integrationId),
                RestHeaders.idempotencyKey(idempotencyKey), request.name(),
                request.enabled(), expected)),
            "inbound_integration", workspaceId)
        .map(changed -> Response
            .ok(InboundIntegrationResponse.of(changed, config.ingestScope(),
                null, null))
            .header(RestHeaders.ETAG,
                RestHeaders.revisionEtag(changed.revision()))
            .build());
  }

  @DELETE
  @Path("/{integrationId}")
  @APIResponse(responseCode = "204", description = "Integração revogada")
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409", description = "Chave reusada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412", description = "Revisão velha",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "503",
      description = "O provedor de identidade não respondeu"
          + " (identity_provider_unavailable); a integração fica marcada e a"
          + " revogação pode ser repetida"
          + " ou o access não deu as permissões (access_unavailable)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  public Uni<Response> remove(@RestPath String workspaceId,
      @RestPath String integrationId,
      @RestHeader(RestHeaders.IF_MATCH) String ifMatch,
      @Parameter(
          required = true) @RestHeader(RestHeaders.IDEMPOTENCY_KEY) String idempotencyKey) {
    long expected = RestHeaders.revision(ifMatch);
    return removeIntegration.execute(new RemoveInboundIntegration.Command(
        new WorkspaceId(workspaceId), new IntegrationId(integrationId),
        RestHeaders.idempotencyKey(idempotencyKey), expected))
        .map(removed -> Response.noContent().build());
  }

  @GET
  @Path("/{integrationId}/receptions")
  @APIResponse(responseCode = "200",
      description = "Página das recepções, da mais recente",
      content = @Content(
          schema = @Schema(implementation = InboundReceptionsResponse.class)))
  @APIResponse(responseCode = "400", description = "Entrada inválida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  public Uni<InboundReceptionsResponse> receptions(
      @RestPath String workspaceId, @RestPath String integrationId,
      @QueryParam("limit") @DefaultValue("20") int limit,
      @QueryParam("cursor") String cursor) {
    return listReceptions.execute(new ListInboundReceptions.Command(
        new WorkspaceId(workspaceId), new IntegrationId(integrationId), limit,
        cursor)).map(InboundReceptionsResponse::of);
  }

  /**
   * WHY: o padrão do serviço é ligada, como nos webhooks; faltar o campo não é
   * recusa.
   */
  private static boolean enabledOrDefault(
      CreateInboundIntegrationRequest request) {
    return request.enabled() == null || request.enabled();
  }

  /** O endereço de token: o endpoint OAuth do Cognito, do SSM de L1. */
  private String tokenUrl() {
    return config.identity().oauthBaseUrl() + TOKEN_PATH;
  }

  /**
   * WHY: o caminho relativo vai como texto, do jeito das outras rotas da
   * plataforma;
   * a URI resolvida pelo runtime sai com o endereço interno, atrás do gateway.
   */
  private static String location(WorkspaceId workspace,
      IntegrationId integration) {
    return "/v1/workspaces/" + workspace.value() + "/inbound-integrations/"
        + integration.value();
  }
}
