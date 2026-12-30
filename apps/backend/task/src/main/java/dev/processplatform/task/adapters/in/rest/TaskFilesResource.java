package dev.processplatform.task.adapters.in.rest;

import java.util.Optional;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Content;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.responses.APIResponse;
import org.jboss.resteasy.reactive.RestHeader;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestResponse;

import dev.processplatform.rest.errors.ErrorResponse;
import dev.processplatform.rest.files.FileDownloads;
import dev.processplatform.task.core.application.service.DownloadTaskFile;
import dev.processplatform.task.core.application.service.SendTaskFile;
import dev.processplatform.task.core.application.service.TaskTarget;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.quarkus.security.Authenticated;
import io.smallrye.mutiny.Uni;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

@Path("/v1/workspaces/{workspaceId}/tasks/{taskId}/files")
@Authenticated
@APIResponse(responseCode = "503",
    description = "O access não deu as permissões (access_unavailable)",
    content = @Content(
        schema = @Schema(implementation = ErrorResponse.class)))
public class TaskFilesResource {

  private final SendTaskFile sendTaskFile;
  private final DownloadTaskFile downloadTaskFile;
  private final Commands commands;

  TaskFilesResource(SendTaskFile sendTaskFile,
      DownloadTaskFile downloadTaskFile, Commands commands) {
    this.sendTaskFile = sendTaskFile;
    this.downloadTaskFile = downloadTaskFile;
    this.commands = commands;
  }

  @Operation(operationId = "sendTaskFile",
      summary = "Envia o arquivo de um campo da tarefa")
  @APIResponse(responseCode = "201", description = "Arquivo guardado",
      content = @Content(
          schema = @Schema(implementation = TaskFileResponse.class)))
  @APIResponse(responseCode = "400",
      description = "Campo, nome ou conteúdo inválido (invalid_input) ou tipo"
          + " que o campo não aceita (file_type_not_accepted)",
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
      description = "Tarefa fechada, vencida, superada ou pausada, limite de"
          + " envios (too_many_files) ou chave de idempotência reaproveitada",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "413",
      description = "Arquivo acima do limite do campo (file_too_large)",
      content = @Content(
          schema = @Schema(implementation = ErrorResponse.class)))
  @POST
  @Consumes(MediaType.APPLICATION_JSON)
  @Produces(MediaType.APPLICATION_JSON)
  public Uni<RestResponse<TaskFileResponse>> send(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String taskId,
      @RestHeader(Commands.IDEMPOTENCY_KEY) @NotNull @Pattern(
          regexp = Commands.KEY_FORMAT) String idempotencyKey,
      @NotNull @Valid TaskFileRequest request) {
    return sendTaskFile
        .execute(new SendTaskFile.Command(target(workspaceId, taskId),
            request.fieldId(), request.name(), request.decoded(),
            commands.request(idempotencyKey),
            Optional.ofNullable(request.groupId())))
        .map(file -> RestResponse.ResponseBuilder
            .create(RestResponse.Status.CREATED, TaskFileResponse.of(file))
            .build());
  }

  @Operation(operationId = "downloadTaskFile",
      summary = "Baixa o arquivo que está na decisão da tarefa")
  @APIResponse(responseCode = "200", description = "O conteúdo do arquivo",
      content = @Content(mediaType = MediaType.APPLICATION_OCTET_STREAM,
          schema = @Schema(type = SchemaType.STRING, format = "binary")))
  @APIResponse(responseCode = "403", description = "Sem permissão",
      content = @Content(mediaType = MediaType.APPLICATION_JSON,
          schema = @Schema(implementation = ErrorResponse.class)))
  @APIResponse(responseCode = "404",
      description = "Tarefa ou arquivo não encontrado",
      content = @Content(mediaType = MediaType.APPLICATION_JSON,
          schema = @Schema(implementation = ErrorResponse.class)))
  @GET
  @Path("/{fileId}/content")
  @Produces(MediaType.APPLICATION_OCTET_STREAM)
  public Uni<RestResponse<byte[]>> download(
      @RestPath @NotBlank String workspaceId,
      @RestPath @NotBlank String taskId, @RestPath @NotBlank String fileId) {
    return downloadTaskFile.execute(target(workspaceId, taskId), fileId).map(
        file -> FileDownloads.attachment(file.name(), file.content().bytes()));
  }

  private static TaskTarget target(String workspaceId, String taskId) {
    return new TaskTarget(new WorkspaceId(workspaceId), new TaskId(taskId));
  }
}
