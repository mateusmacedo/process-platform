package dev.processplatform.board.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.AttachFile;
import dev.processplatform.board.core.application.service.AttachLink;
import dev.processplatform.board.core.application.service.CardTarget;
import dev.processplatform.board.core.application.service.DownloadAttachment;
import dev.processplatform.board.core.application.service.ListAttachments;
import dev.processplatform.board.core.application.service.RemoveAttachment;
import dev.processplatform.board.core.domain.model.Attachment;
import dev.processplatform.board.core.domain.model.AttachmentContent;
import dev.processplatform.board.core.domain.model.AttachmentId;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.persistence.Receipt;
import dev.processplatform.rest.errors.ErrorResponse;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * Os anexos do cartão, arquivos e links (ADR 0036). NOTE: anexar e tirar um
 * anexo mudam a contagem do cartão, e por isso a revisão dele; o
 * {@code If-Match} é opcional, como nos comandos de política (ADR 0037). O
 * arquivo sai sempre como {@code application/octet-stream}, para baixar, e
 * nunca é aberto pelo navegador na origem do painel.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(mediaType = MediaType.APPLICATION_JSON,
        schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404",
    description = "Cartão ou anexo não encontrado",
    content = @Content(mediaType = MediaType.APPLICATION_JSON,
        schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(mediaType = MediaType.APPLICATION_JSON,
        schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}/attachments")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class CardAttachmentsResource {

  static final String NO_SNIFFING = "X-Content-Type-Options";
  static final String NO_STORE = "no-store";

  private final ListAttachments listAttachments;
  private final AttachFile attachFile;
  private final AttachLink attachLink;
  private final RemoveAttachment removeAttachment;
  private final DownloadAttachment downloadAttachment;
  private final Commands commands;

  CardAttachmentsResource(ListAttachments listAttachments,
      AttachFile attachFile, AttachLink attachLink,
      RemoveAttachment removeAttachment,
      DownloadAttachment downloadAttachment, Commands commands) {
    this.listAttachments = listAttachments;
    this.attachFile = attachFile;
    this.attachLink = attachLink;
    this.removeAttachment = removeAttachment;
    this.downloadAttachment = downloadAttachment;
    this.commands = commands;
  }

  @APIResponse(responseCode = "200",
      description = "Os anexos do cartão, do mais antigo ao mais recente",
      content = @Content(
          schema = @Schema(implementation = AttachmentsResponse.class)))
  @GET
  public Uni<AttachmentsResponse> list(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId) {
    return listAttachments
        .execute(new ListAttachments.Command(new WorkspaceId(workspaceId),
            new CardId(cardId)))
        .map(AttachmentsResponse::of);
  }

  @APIResponse(responseCode = "201", description = "Arquivo anexado",
      content = @Content(
          schema = @Schema(implementation = AttachmentResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Cartão com o máximo de anexos, disputa com outro pedido"
          + " ou chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "413",
      description = "Arquivo acima de 500 KB (attachment_too_large)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<AttachmentResponse>> attachFile(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid AttachmentFileRequest request) {
    return commands.run(workspaceId, AttachFile.REQUIRED, idempotencyKey,
        command -> attachFile
            .execute(new AttachFile.Command(
                target(workspaceId, cardId, ifMatch, command), request.name(),
                new AttachmentContent(request.mediaType(), request.bytes())))
            .map(CardAttachmentsResource::created),
        CardAttachmentsResource::replay);
  }

  @APIResponse(responseCode = "201", description = "Link anexado",
      content = @Content(
          schema = @Schema(implementation = AttachmentResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Cartão com o máximo de anexos, disputa com outro pedido"
          + " ou chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Path("/links")
  public Uni<RestResponse<AttachmentResponse>> attachLink(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid AttachmentLinkRequest request) {
    return commands.run(workspaceId, AttachLink.REQUIRED, idempotencyKey,
        command -> attachLink
            .execute(new AttachLink.Command(
                target(workspaceId, cardId, ifMatch, command), request.name(),
                request.url()))
            .map(CardAttachmentsResource::created),
        CardAttachmentsResource::replay);
  }

  @APIResponse(responseCode = "204", description = "Anexo tirado do cartão")
  @APIResponse(responseCode = "400", description = "Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Disputa com outro pedido ou chave de idempotência"
          + " reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O cartão mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  @Path("/{attachmentId}")
  public Uni<Void> remove(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestPath @NotBlank String attachmentId,
      @RestHeader(HttpHeaders.IF_MATCH) @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(workspaceId, RemoveAttachment.REQUIRED, idempotencyKey,
        command -> removeAttachment.execute(new RemoveAttachment.Command(
            target(workspaceId, cardId, ifMatch, command),
            new AttachmentId(attachmentId))),
        receipt -> Uni.createFrom().voidItem());
  }

  @APIResponse(responseCode = "200",
      description = "O conteúdo do arquivo, para baixar com o nome dele",
      content = @Content(mediaType = MediaType.APPLICATION_OCTET_STREAM,
          schema = @Schema(type = SchemaType.STRING, format = "binary")))
  @GET
  @Path("/{attachmentId}/content")
  @Produces(MediaType.APPLICATION_OCTET_STREAM)
  public Uni<RestResponse<byte[]>> download(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestPath @NotBlank String attachmentId) {
    return downloadAttachment
        .execute(new DownloadAttachment.Command(new WorkspaceId(workspaceId),
            new CardId(cardId), new AttachmentId(attachmentId)))
        .map(CardAttachmentsResource::file);
  }

  private static CardTarget target(String workspaceId, String cardId,
      String ifMatch, CommandRequest command) {
    return new CardTarget(new WorkspaceId(workspaceId), new CardId(cardId),
        Revisions.fromOptionalIfMatch(ifMatch), command);
  }

  private static Uni<RestResponse<AttachmentResponse>> replay(
      Receipt receipt) {
    return Uni.createFrom().item(created(receipt.result(Attachment.class)));
  }

  private static RestResponse<AttachmentResponse> created(
      Attachment attachment) {
    return RestResponse.ResponseBuilder.create(RestResponse.Status.CREATED,
        AttachmentResponse.of(attachment)).build();
  }

  private static RestResponse<byte[]> file(
      DownloadAttachment.Download download) {
    return RestResponse.ResponseBuilder.ok(download.content().bytes())
        .type(MediaType.APPLICATION_OCTET_STREAM_TYPE)
        .header(HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment(download.attachment().name()))
        .header(NO_SNIFFING, "nosniff")
        .header(HttpHeaders.CACHE_CONTROL, NO_STORE).build();
  }
}
