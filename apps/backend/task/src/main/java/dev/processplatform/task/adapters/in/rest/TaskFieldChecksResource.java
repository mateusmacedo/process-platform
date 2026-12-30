package dev.processplatform.task.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestPath;
import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.task.core.application.service.CheckTaskField;
import dev.processplatform.task.core.application.service.TaskTarget;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * NOTE: é uma consulta, por isso não leva Idempotency-Key; é POST para o valor
 * não ir na URL (ADR 0054).
 */
@Path("/v1/workspaces/{workspaceId}/tasks/{taskId}/field-checks")
@Authenticated
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class TaskFieldChecksResource {

  private final CheckTaskField checkTaskField;

  TaskFieldChecksResource(CheckTaskField checkTaskField) {
    this.checkTaskField = checkTaskField;
  }

  @Operation(operationId = "checkTaskField",
      summary = "Confere na API do desenho o valor de um campo da tarefa")
  @APIResponse(responseCode = "200", description = "Veredito da conferência",
      content = @Content(
          schema = @Schema(implementation = FieldCheckResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Campo sem conferência, ou valor vazio ou grande demais"
          + " (invalid_input)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "403",
      description = "Sem tasks:complete (forbidden) ou sem responder pela"
          + " tarefa (not_assignee)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404", description = "Tarefa não encontrada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "409",
      description = "Tarefa fechada, vencida, superada ou pausada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "429",
      description = "Limite de conferências atingido (too_many_checks)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  public Uni<FieldCheckResponse> check(@RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String taskId,
      @NotNull @Valid FieldCheckRequest request) {
    TaskTarget target = new TaskTarget(new WorkspaceId(workspaceId),
        new TaskId(taskId));
    return checkTaskField
        .execute(new CheckTaskField.Command(target, request.fieldId(),
            request.value()))
        .map(FieldCheckResponse::of);
  }
}
