package dev.processplatform.board.adapters.in.rest;

import java.net.URI;
import java.util.List;
import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.extensions.Extension;
import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.board.core.application.service.AutomationQueries;
import dev.processplatform.board.core.application.service.AutomationWriteCases;
import dev.processplatform.board.core.application.service.CreateAutomation;
import dev.processplatform.board.core.application.service.EditAutomation;
import dev.processplatform.board.core.application.service.FindAutomation;
import dev.processplatform.board.core.application.service.ListAutomationExecutions;
import dev.processplatform.board.core.application.service.ListAutomations;
import dev.processplatform.board.core.application.service.RemoveAutomation;
import dev.processplatform.board.core.application.service.TestAutomation;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.persistence.Outcome;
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
import jakarta.ws.rs.PATCH;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * As automações do quadro (ADR 0047). Ler exige {@code boards:read}; criar,
 * alterar, excluir e testar exigem {@code boards:update}. O teste a seco não
 * grava nada, por isso não passa pela chave de idempotência.
 */
@APIResponse(responseCode = "400",
    description = "Entrada inválida ou Idempotency-Key ausente",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "403", description = "Sem permissão",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Não encontrado",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Automations Resource")
@Path("/v1/workspaces/{workspaceId}/boards/{boardId}/automations")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class AutomationsResource {

  private final CreateAutomation createAutomation;
  private final EditAutomation editAutomation;
  private final RemoveAutomation removeAutomation;
  private final ListAutomations listAutomations;
  private final FindAutomation findAutomation;
  private final TestAutomation testAutomation;
  private final ListAutomationExecutions listAutomationExecutions;
  private final Commands commands;

  AutomationsResource(AutomationWriteCases writes, AutomationQueries queries,
      Commands commands) {
    this.createAutomation = writes.createAutomation();
    this.editAutomation = writes.editAutomation();
    this.removeAutomation = writes.removeAutomation();
    this.listAutomations = queries.listAutomations();
    this.findAutomation = queries.findAutomation();
    this.testAutomation = writes.testAutomation();
    this.listAutomationExecutions = queries.listAutomationExecutions();
    this.commands = commands;
  }

  @APIResponse(responseCode = "200", description = "As automações do quadro",
      content = @Content(
          schema = @Schema(implementation = AutomationsResponse.class)))
  @GET
  public Uni<AutomationsResponse> list(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId) {
    return listAutomations
        .execute(new WorkspaceId(workspaceId), new BoardId(boardId))
        .map(found -> new AutomationsResponse(found.stream()
            .map(AutomationResponse::of).toList()));
  }

  @APIResponse(responseCode = "200",
      description = "Uma página do histórico de execuções da automação",
      content = @Content(schema = @Schema(
          implementation = AutomationExecutionsResponse.class)))
  @APIResponse(responseCode = "400", description = "Cursor inválido",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{automationId}/executions")
  public Uni<AutomationExecutionsResponse> executions(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String automationId,
      @RestQuery String cursor) {
    return listAutomationExecutions
        .execute(new ListAutomationExecutions.Command(
            new WorkspaceId(workspaceId), new BoardId(boardId),
            new AutomationId(automationId), Optional.ofNullable(cursor)))
        .map(AutomationExecutionsResponse::of);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "A automação, com a revisão dela no ETag",
      content = @Content(
          schema = @Schema(implementation = AutomationResponse.class)))
  @GET
  @Path("/{automationId}")
  public Uni<RestResponse<AutomationResponse>> find(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String automationId) {
    return findAutomation
        .execute(new WorkspaceId(workspaceId), new BoardId(boardId),
            new AutomationId(automationId))
        .map(automation -> reply(Outcome.CHANGED, automation));
  }

  @APIResponse(responseCode = "201", headers = {
      @Header(ref = Revisions.ETAG),
      @Header(name = HttpHeaders.LOCATION,
          description = "A rota da automação criada")},
      description = "Automação criada",
      content = @Content(
          schema = @Schema(implementation = AutomationResponse.class)))
  @APIResponse(responseCode = "422",
      description = "A automação não confere com o quadro: os campos recusados"
          + " vêm em fields",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<AutomationResponse>> create(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid AutomationBody request) {
    return commands.run(workspaceId, CreateAutomation.REQUIRED,
        idempotencyKey,
        command -> RefusedWrites
            .observed(createAutomation.execute(new CreateAutomation.Command(
                new WorkspaceId(workspaceId), new BoardId(boardId),
                request.toDefinition(), command)), "automation", workspaceId)
            .map(automation -> reply(Outcome.CREATED, automation)),
        AutomationsResource::replay);
  }

  @APIResponse(responseCode = "200", headers = @Header(ref = Revisions.ETAG),
      description = "Automação alterada, com a revisão nova no ETag",
      content = @Content(
          schema = @Schema(implementation = AutomationResponse.class)))
  @APIResponse(responseCode = "412",
      description = "A automação mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "A automação não confere com o quadro: os campos recusados"
          + " vêm em fields",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @PATCH
  @Path("/{automationId}")
  public Uni<RestResponse<AutomationResponse>> edit(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String automationId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid AutomationBody request) {
    return commands.run(workspaceId, EditAutomation.REQUIRED, idempotencyKey,
        command -> RefusedWrites
            .observed(editAutomation.execute(new EditAutomation.Command(
                new WorkspaceId(workspaceId), new BoardId(boardId),
                new AutomationId(automationId),
                Revisions.fromIfMatch(ifMatch), request.toDefinition(),
                command)), "automation", workspaceId)
            .map(automation -> reply(Outcome.CHANGED, automation)),
        AutomationsResource::replay);
  }

  @APIResponse(responseCode = "204", description = "Automação removida")
  @APIResponse(responseCode = "412",
      description = "A automação mudou desde a leitura do If-Match",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @DELETE
  @Path("/{automationId}")
  public Uni<Void> remove(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String automationId,
      @RestHeader(HttpHeaders.IF_MATCH) @NotNull @Pattern(
          regexp = Revisions.IF_MATCH) String ifMatch,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey) {
    return commands.run(workspaceId, RemoveAutomation.REQUIRED, idempotencyKey,
        command -> removeAutomation.execute(new RemoveAutomation.Command(
            new WorkspaceId(workspaceId), new BoardId(boardId),
            new AutomationId(automationId), Revisions.fromIfMatch(ifMatch),
            command)),
        receipt -> Uni.createFrom().voidItem());
  }

  @APIResponse(responseCode = "200",
      description = "O que a automação faria com o evento de exemplo",
      content = @Content(schema = @Schema(
          implementation = AutomationTestBody.AutomationRunResponse.class)))
  @Extension(name = "x-idempotency-exempt",
      value = "Só ensaia a automação sobre o evento de exemplo; não grava nada")
  @POST
  @Path("/{automationId}/test-runs")
  public Uni<AutomationTestBody.AutomationRunResponse> testRun(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String boardId,
      @RestPath @NotBlank String automationId,
      @NotNull @Valid AutomationTestBody request) {
    return testAutomation
        .execute(new TestAutomation.Command(new WorkspaceId(workspaceId),
            new BoardId(boardId), new AutomationId(automationId),
            request.toSample()))
        .map(AutomationTestBody.AutomationRunResponse::of);
  }

  private static Uni<RestResponse<AutomationResponse>> replay(Receipt receipt) {
    return Uni.createFrom().item(reply(receipt.outcome(),
        receipt.result(Automation.class)));
  }

  private static RestResponse<AutomationResponse> reply(Outcome outcome,
      Automation automation) {
    RestResponse.ResponseBuilder<AutomationResponse> builder = RestResponse.ResponseBuilder
        .create(
            outcome == Outcome.CREATED
                ? RestResponse.Status.CREATED
                : RestResponse.Status.OK,
            AutomationResponse.of(automation))
        .tag(Revisions.toEtag(automation.revision()));
    if (outcome == Outcome.CREATED) {
      builder.location(URI.create(location(automation)));
    }
    return builder.build();
  }

  private static String location(Automation automation) {
    return "/v1/workspaces/" + automation.workspace().value() + "/boards/"
        + automation.board().value() + "/automations/"
        + automation.id().value();
  }

  @Schema(description = "As automações de um quadro")
  public record AutomationsResponse(List<AutomationResponse> items) {
  }
}
