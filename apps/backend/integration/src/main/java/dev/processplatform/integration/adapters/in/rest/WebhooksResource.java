package dev.processplatform.integration.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;

import dev.processplatform.integration.core.application.service.ChangeWebhook;
import dev.processplatform.integration.core.application.service.CreateWebhook;
import dev.processplatform.integration.core.application.service.ListWebhooks;
import dev.processplatform.integration.core.application.service.RemoveWebhook;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/**
 * As inscrições de webhook do workspace, administradas por quem tem
 * {@code workspace:manage}. Toda escrita pede {@code Idempotency-Key}; alterar
 * e
 * excluir pedem o {@code If-Match} com a revisão lida (ADR 0048).
 */
@Path("/v1/workspaces/{workspaceId}/webhooks")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class WebhooksResource {

  private final ListWebhooks listWebhooks;
  private final CreateWebhook createWebhook;
  private final ChangeWebhook changeWebhook;
  private final RemoveWebhook removeWebhook;

  WebhooksResource(ListWebhooks listWebhooks, CreateWebhook createWebhook,
      ChangeWebhook changeWebhook, RemoveWebhook removeWebhook) {
    this.listWebhooks = listWebhooks;
    this.createWebhook = createWebhook;
    this.changeWebhook = changeWebhook;
    this.removeWebhook = removeWebhook;
  }

  @GET
  @APIResponse(responseCode = "200", description = "Lista",
      content = @Content(
          schema = @Schema(implementation = WebhooksResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  public Uni<WebhooksResponse> list(@RestPath String workspaceId) {
    return listWebhooks.execute(new WorkspaceId(workspaceId))
        .map(found -> new WebhooksResponse(found.stream()
            .map(WebhookResponse::of).toList()));
  }

  /** 201 com o segredo, uma vez; a repetição com a mesma chave não o devolve. */
  @POST
  @Consumes(MediaType.APPLICATION_JSON)
  @APIResponse(responseCode = "201", headers = {@Header(ref = RestHeaders.ETAG),
      @Header(ref = RestHeaders.LOCATION)},
      description = "Inscrição criada; o segredo sai só nesta resposta,"
          + " e a repetição com a mesma chave não o devolve",
      content = @Content(
          schema = @Schema(implementation = WebhookResponse.class)))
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
      description = "Campos ou destino recusados (webhook_invalid,"
          + " invalid_destination, webhook_limit_reached)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  public Uni<Response> create(@RestPath String workspaceId,
      @Parameter(
          required = true) @RestHeader(RestHeaders.IDEMPOTENCY_KEY) String idempotencyKey,
      @Valid @NotNull CreateWebhookRequest request) {
    WorkspaceId workspace = new WorkspaceId(workspaceId);
    return RefusedWrites
        .observed(createWebhook.execute(new CreateWebhook.Command(workspace,
            RestHeaders.idempotencyKey(idempotencyKey), request.name(),
            request.url(), request.events(), request.enabled())),
            "webhook", workspaceId)
        .map(created -> Response
            .status(Response.Status.CREATED)
            .header(RestHeaders.LOCATION,
                location(workspace, created.subscription().id()))
            .header(RestHeaders.ETAG,
                RestHeaders.revisionEtag(created.subscription().revision()))
            .entity(
                WebhookResponse.of(created.subscription(), created.secret()))
            .build());
  }

  @PATCH
  @Path("/{webhookId}")
  @Consumes(MediaType.APPLICATION_JSON)
  @APIResponse(responseCode = "200", headers = @Header(ref = RestHeaders.ETAG),
      description = "Inscrição alterada, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = WebhookResponse.class)))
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
      description = "Chave reusada ou inscrição em remoção",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412", description = "Revisão velha",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "Campos ou destino recusados",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = "Falta o If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  public Uni<Response> change(@RestPath String workspaceId,
      @RestPath String webhookId,
      @RestHeader(RestHeaders.IF_MATCH) String ifMatch,
      @Parameter(
          required = true) @RestHeader(RestHeaders.IDEMPOTENCY_KEY) String idempotencyKey,
      @Valid @NotNull ChangeWebhookRequest request) {
    long expected = RestHeaders.revision(ifMatch);
    return RefusedWrites
        .observed(changeWebhook.execute(new ChangeWebhook.Command(
            new WorkspaceId(workspaceId), new WebhookId(webhookId),
            RestHeaders.idempotencyKey(idempotencyKey), expected,
            request.name(), request.url(), request.events(),
            request.enabled())),
            "webhook", workspaceId)
        .map(changed -> Response.ok(WebhookResponse.of(changed))
            .header(RestHeaders.ETAG,
                RestHeaders.revisionEtag(changed.revision()))
            .build());
  }

  @DELETE
  @Path("/{webhookId}")
  @APIResponse(responseCode = "204", description = "Inscrição removida")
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
  @APIResponse(responseCode = "500",
      description = "Falha ao apagar o segredo; a inscrição fica marcada"
          + " e a remoção pode ser repetida",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  public Uni<Response> remove(@RestPath String workspaceId,
      @RestPath String webhookId,
      @RestHeader(RestHeaders.IF_MATCH) String ifMatch,
      @Parameter(
          required = true) @RestHeader(RestHeaders.IDEMPOTENCY_KEY) String idempotencyKey) {
    long expected = RestHeaders.revision(ifMatch);
    return removeWebhook.execute(new RemoveWebhook.Command(
        new WorkspaceId(workspaceId), new WebhookId(webhookId),
        RestHeaders.idempotencyKey(idempotencyKey), expected))
        .map(removed -> Response.noContent().build());
  }

  /**
   * WHY: o caminho relativo vai como texto, do jeito das outras rotas da
   * plataforma;
   * a URI resolvida pelo runtime sai com o endereço interno, atrás do gateway.
   */
  private static String location(WorkspaceId workspace, WebhookId webhook) {
    return "/v1/workspaces/" + workspace.value() + "/webhooks/"
        + webhook.value();
  }
}
