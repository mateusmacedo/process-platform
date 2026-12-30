package dev.processplatform.integration.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.parameters.Parameter;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import dev.processplatform.integration.core.application.service.ListDeliveries;
import dev.processplatform.integration.core.application.service.RedeliverDelivery;
import dev.processplatform.integration.core.domain.model.DeliveryId;
import dev.processplatform.integration.core.domain.model.DeliveryPage;
import dev.processplatform.integration.core.domain.model.WebhookId;
import dev.processplatform.integration.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/** As entregas de uma inscrição, e o reenvio manual com o mesmo webhook-id. */
@Path("/v1/workspaces/{workspaceId}/webhooks/{webhookId}")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class WebhookDeliveriesResource {

  private final ListDeliveries listDeliveries;
  private final RedeliverDelivery redeliverDelivery;

  WebhookDeliveriesResource(ListDeliveries listDeliveries,
      RedeliverDelivery redeliverDelivery) {
    this.listDeliveries = listDeliveries;
    this.redeliverDelivery = redeliverDelivery;
  }

  @GET
  @Path("/deliveries")
  @APIResponse(responseCode = "200",
      description = "Uma página das entregas, das mais novas")
  @APIResponse(responseCode = "400", description = "Cursor inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Não existe no workspace",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  public Uni<DeliveriesResponse> list(@RestPath String workspaceId,
      @RestPath String webhookId, @RestQuery String cursor) {
    return listDeliveries.execute(new ListDeliveries.Command(
        new WorkspaceId(workspaceId), new WebhookId(webhookId),
        cursor))
        .map(WebhookDeliveriesResource::page);
  }

  /** 202: a tentativa fica agendada para já; quem a envia é a entrega. */
  @POST
  @Path("/deliveries/{deliveryId}/redeliveries")
  @APIResponse(responseCode = "202",
      description = "Tentativa agendada para já, com o mesmo webhook-id",
      content = @Content(
          schema = @Schema(implementation = DeliveryResponse.class)))
  @APIResponse(responseCode = "400", description = "Falta a Idempotency-Key",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Entrega inexistente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Tentativa pendente ou em andamento"
          + " (delivery_in_progress), ou chave reusada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  public Uni<Response> redeliver(@RestPath String workspaceId,
      @RestPath String webhookId, @RestPath String deliveryId,
      @Parameter(
          required = true) @RestHeader(RestHeaders.IDEMPOTENCY_KEY) String idempotencyKey) {
    return redeliverDelivery.execute(new RedeliverDelivery.Command(
        new WorkspaceId(workspaceId), new WebhookId(webhookId),
        new DeliveryId(deliveryId),
        RestHeaders.idempotencyKey(idempotencyKey)))
        .map(delivery -> Response.accepted(DeliveryResponse.of(delivery))
            .build());
  }

  private static DeliveriesResponse page(DeliveryPage page) {
    String next = page.nextCursor() == null || page.nextCursor().isEmpty()
        ? null
        : page.nextCursor();
    return new DeliveriesResponse(page.items().stream()
        .map(DeliveryResponse::of).toList(), next);
  }
}
