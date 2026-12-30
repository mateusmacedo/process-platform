package dev.processplatform.task.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.headers.Header;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.task.core.application.service.DecideTask;
import dev.processplatform.task.core.application.service.TaskTarget;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * A decisão da pessoa na tarefa (ADR 0040): grava a decisão e o
 * {@code task.decided.v1} na mesma transação e responde com o recibo; o
 * processo aplica a decisão depois. Decidir assume a tarefa: ela precisa ser
 * de quem decide, livre ou já assumida por essa pessoa. O {@code Location}
 * aponta a tarefa.
 */
@APIResponse(responseCode = "403",
    description = "Sem a permissão tasks:complete (forbidden), sem responder"
        + " pela tarefa ou com ela assumida por outra pessoa (not_assignee)",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "404", description = "Tarefa não encontrada",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@APIResponse(responseCode = "500", description = "Erro interno",
    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
@Tag(name = "Tasks Resource")
@Path("/v1/workspaces/{workspaceId}/tasks/{taskId}/decisions")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class TaskDecisionsResource {

  static final String LOCATION = "Location";

  private final DecideTask decideTask;
  private final Commands commands;

  TaskDecisionsResource(DecideTask decideTask, Commands commands) {
    this.decideTask = decideTask;
    this.commands = commands;
  }

  @APIResponse(responseCode = "202",
      headers = @Header(name = LOCATION, description = "O caminho da tarefa",
          schema = @Schema(type = SchemaType.STRING)),
      description = "O recibo: a decisão gravada, a caminho do processo",
      content = @Content(
          schema = @Schema(implementation = DecisionReceiptResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Entrada inválida, decisão que a etapa não aceita ou"
          + " Idempotency-Key ausente (invalid_input), ou mais de 50 valores"
          + " distintos para conferir por API (too_many_checked_values)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "A tarefa já foi decidida ou fechada (task_closed), a"
          + " etapa foi resolvida sem ela (task_superseded), o prazo venceu"
          + " (task_expired), a execução está pausada (run_paused), a chave"
          + " de idempotência foi usada em outro pedido"
          + " (idempotency_key_reused), outro pedido mudava a tarefa ao mesmo"
          + " tempo (conflict) ou a API de um campo que exige resposta não"
          + " respondeu (field_check_unavailable)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "422",
      description = "A API recusou o valor de um campo (field_check_refused)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "429",
      description = "Limite de conferências atingido (too_many_checks)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<RestResponse<DecisionReceiptResponse>> decide(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String taskId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid DecisionRequest request) {
    WorkspaceId workspace = new WorkspaceId(workspaceId);
    TaskId task = new TaskId(taskId);
    return commands.run(workspace, DecideTask.REQUIRED, task,
        idempotencyKey, command -> decideTask
            .execute(new DecideTask.Command(new TaskTarget(workspace, task),
                request.toDecision(), command))
            .map(decided -> accepted(workspace, decided)),
        receipt -> Uni.createFrom()
            .item(accepted(workspace, receipt.result())));
  }

  private static RestResponse<DecisionReceiptResponse> accepted(
      WorkspaceId workspace, HumanTask task) {
    return RestResponse.ResponseBuilder
        .create(RestResponse.Status.ACCEPTED,
            DecisionReceiptResponse.of(task))
        .header(LOCATION, "/v1/workspaces/" + workspace.value() + "/tasks/"
            + task.id().value())
        .build();
  }
}
