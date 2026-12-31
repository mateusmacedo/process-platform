package dev.processplatform.board.adapters.in.rest;

import jakarta.ws.rs.core.HttpHeaders;
import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.AddComment;
import dev.processplatform.board.core.application.service.ListComments;
import dev.processplatform.board.core.application.service.RemoveComment;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.Comment;
import dev.processplatform.board.core.domain.model.CommentId;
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
import jakarta.ws.rs.core.MediaType;

/**
 * Os comentários do cartão, recurso próprio dele. NOTE: o comentário não se
 * edita e não tem revisão; por isso a remoção não pede {@code If-Match}, e só
 * quem o escreveu o remove.
 */
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404",
    description = "Cartão ou comentário não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Path("/v1/workspaces/{workspaceId}/cards/{cardId}/comments")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class CardCommentsResource {

  private final ListComments listComments;
  private final AddComment addComment;
  private final RemoveComment removeComment;
  private final Commands commands;

  CardCommentsResource(ListComments listComments, AddComment addComment,
      RemoveComment removeComment, Commands commands) {
    this.listComments = listComments;
    this.addComment = addComment;
    this.removeComment = removeComment;
    this.commands = commands;
  }

  @APIResponse(responseCode = "200",
      description = "Página dos comentários, do mais antigo ao mais recente",
      content = @Content(
          schema = @Schema(implementation = CommentsResponse.class)))
  @APIResponse(responseCode = "400", description = "Cursor inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  public Uni<CommentsResponse> list(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId, @RestQuery String cursor) {
    return listComments
        .execute(new ListComments.Command(new WorkspaceId(workspaceId),
            new CardId(cardId), cursor))
        .map(CommentsResponse::of);
  }

  @APIResponse(responseCode = "201", headers = @Header(ref = Revisions.ETAG),
      description = "Comentário criado",
      content = @Content(
          schema = @Schema(implementation = CommentResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida ou Idempotency-Key ausente",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<CommentResponse>> add(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid CommentRequest request) {
    return commands.run(workspaceId, AddComment.REQUIRED, idempotencyKey,
        command -> addComment
            .execute(new AddComment.Command(new WorkspaceId(workspaceId),
                new CardId(cardId), request.text(), command))
            .map(CardCommentsResource::created),
        CardCommentsResource::replay);
  }

  @APIResponse(responseCode = "204", description = "Comentário removido")
  @APIResponse(responseCode = "400",
      description = "Idempotency-Key ou If-Match ausente ou inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "412",
      description = "O comentário mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  @Path("/{commentId}")
  public Uni<Void> remove(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String cardId, @RestPath @NotBlank String commentId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(workspaceId, RemoveComment.REQUIRED, idempotencyKey,
        command -> removeComment.execute(new RemoveComment.Command(
            new WorkspaceId(workspaceId), new CardId(cardId),
            new CommentId(commentId), Revisions.fromIfMatch(ifMatch),
            command)),
        receipt -> Uni.createFrom().voidItem());
  }

  private static Uni<RestResponse<CommentResponse>> replay(Receipt receipt) {
    return Uni.createFrom().item(created(receipt.result(Comment.class)));
  }

  private static RestResponse<CommentResponse> created(Comment comment) {
    return RestResponse.ResponseBuilder
        .create(RestResponse.Status.CREATED, CommentResponse.of(comment))
        .header(Revisions.ETAG, Revisions.toEtag(comment.revision())).build();
  }
}
