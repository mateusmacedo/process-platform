package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;
import org.jboss.resteasy.reactive.RestResponse.ResponseBuilder;

import dev.processplatform.process.core.application.service.ChangePartner;
import dev.processplatform.process.core.application.service.CreatePartner;
import dev.processplatform.process.core.application.service.ListPartners;
import dev.processplatform.process.core.application.service.RemovePartner;
import dev.processplatform.process.core.application.service.ViewPartner;
import dev.processplatform.process.core.domain.model.Partner;
import dev.processplatform.process.core.domain.model.PartnerExtensions;
import dev.processplatform.process.core.domain.model.PartnerId;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: os parceiros do workspace, as empresas ({@code PartnerEntity} do BPMN)
 * e os papéis ({@code PartnerRole}) com que os processos conversam,
 * administrados por quem tem {@code workspace:manage}; a lista e a leitura
 * aceitam também {@code processes:read}, de quem desenha processos. Parceiro
 * de outro workspace responde {@code 404}. A alteração e a remoção exigem o
 * {@code If-Match} com a revisão lida ({@code 428} sem ele, {@code 412} com
 * revisão velha), como nas conexões; o {@code ETag} das respostas é a revisão.
 * A leitura de um parceiro diz em quais processos ele é usado, e o que alguma
 * versão publicada cita não sai ({@code 409 partner_in_use}).
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida: corpo, parâmetro ou campo do parceiro",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão no workspace",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/partners")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class PartnersResource {

  private static final String NOT_FOUND = "O parceiro não existe no workspace"
      + " (not_found)";
  private static final String NAME_TAKEN = "Outro parceiro do mesmo tipo já"
      + " tem o nome no workspace (conflict)";
  private static final String IN_USE = "Uma versão publicada de processo cita"
      + " o parceiro (partner_in_use); a mensagem diz em quais processos";
  private static final String STALE = "O parceiro mudou desde a leitura do"
      + " If-Match";
  private static final String NO_IF_MATCH = "Falta o If-Match";

  private final ListPartners listPartners;
  private final CreatePartner createPartner;
  private final ViewPartner viewPartner;
  private final ChangePartner changePartner;
  private final RemovePartner removePartner;

  private final KeyedRequests keyed;

  PartnersResource(ListPartners listPartners, CreatePartner createPartner,
      ViewPartner viewPartner, ChangePartner changePartner,
      RemovePartner removePartner, KeyedRequests keyed) {
    this.listPartners = listPartners;
    this.createPartner = createPartner;
    this.viewPartner = viewPartner;
    this.changePartner = changePartner;
    this.removePartner = removePartner;
    this.keyed = keyed;
  }

  @APIResponse(responseCode = "200",
      description = "Os parceiros do workspace, por tipo e nome, ou só os do"
          + " tipo pedido (entity ou role)",
      content = @Content(
          schema = @Schema(implementation = PartnersResponse.class)))
  @GET
  public Uni<PartnersResponse> list(@RestPath @NotBlank String workspaceId,
      @RestQuery String type) {
    return listPartners
        .execute(new ListPartners.Command(new WorkspaceId(workspaceId), type))
        .map(PartnersResponse::of);
  }

  @APIResponse(responseCode = "201", headers = {@Header(ref = IfMatch.ETAG),
      @Header(ref = ProcessReplies.LOCATION)},
      description = "Parceiro criado",
      content = @Content(
          schema = @Schema(implementation = PartnerResponse.class)))
  @APIResponse(responseCode = "409", description = NAME_TAKEN,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<RestResponse<PartnerResponse>> create(
      @RestPath @NotBlank String workspaceId,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey,
      @NotNull CreatePartnerRequest request) {
    return createPartner
        .execute(new CreatePartner.Command(new WorkspaceId(workspaceId),
            request.type(), request.name(), request.description(),
            PartnerExtensions.of(request.extensionElements()),
            keyed.keyFor("createPartner", idempotencyKey)))
        .map(PartnersResource::created);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = IfMatch.ETAG),
      description = "O parceiro, com a revisão no ETag e os processos que o"
          + " usam",
      content = @Content(
          schema = @Schema(implementation = PartnerResponse.class)))
  @APIResponse(responseCode = "404", description = NOT_FOUND,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{partnerId}")
  public Uni<RestResponse<PartnerResponse>> view(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String partnerId) {
    return viewPartner
        .execute(new ViewPartner.Command(new WorkspaceId(workspaceId),
            new PartnerId(partnerId)))
        .map(found -> current(found.partner(),
            PartnerResponse.of(found.partner(), found.usedBy())));
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = IfMatch.ETAG),
      description = "Parceiro alterado, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = PartnerResponse.class)))
  @APIResponse(responseCode = "404", description = NOT_FOUND,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409", description = NAME_TAKEN,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412", description = STALE,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = NO_IF_MATCH,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PATCH
  @Path("/{partnerId}")
  @Consumes(MediaType.APPLICATION_JSON)
  public Uni<RestResponse<PartnerResponse>> change(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String partnerId,
      @RestHeader("If-Match") String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey,
      @NotNull ChangePartnerRequest request) {
    long expected = IfMatch.partner(ifMatch);
    return changePartner
        .execute(new ChangePartner.Command(new WorkspaceId(workspaceId),
            new PartnerId(partnerId), request.type(), request.changes(),
            expected,
            keyed.keyFor("changePartner", idempotencyKey)))
        .map(changed -> current(changed, PartnerResponse.of(changed)));
  }

  @APIResponse(responseCode = "204", description = "Parceiro removido")
  @APIResponse(responseCode = "404", description = NOT_FOUND,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409", description = IN_USE,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412", description = STALE,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "428", description = NO_IF_MATCH,
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  @Path("/{partnerId}")
  public Uni<RestResponse<Void>> remove(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String partnerId,
      @RestHeader("If-Match") String ifMatch,
      @RestHeader(KeyedRequests.HEADER) @NotNull @Pattern(
          regexp = KeyedRequests.FORMAT) String idempotencyKey) {
    long expected = IfMatch.partner(ifMatch);
    return removePartner
        .execute(new RemovePartner.Command(new WorkspaceId(workspaceId),
            new PartnerId(partnerId), expected,
            keyed.keyFor("removePartner", idempotencyKey)))
        .map(done -> ResponseBuilder.<Void>noContent().build());
  }

  private static RestResponse<PartnerResponse> current(Partner partner,
      PartnerResponse response) {
    return ResponseBuilder.ok(response)
        .header(IfMatch.ETAG, IfMatch.toEtag(partner.revision())).build();
  }

  private static RestResponse<PartnerResponse> created(Partner partner) {
    return ResponseBuilder
        .create(RestResponse.Status.CREATED, PartnerResponse.of(partner))
        .header(IfMatch.ETAG, IfMatch.toEtag(partner.revision()))
        .header(ProcessReplies.LOCATION, "/v1/workspaces/"
            + partner.workspace().value() + "/partners/"
            + partner.id().value())
        .build();
  }
}
