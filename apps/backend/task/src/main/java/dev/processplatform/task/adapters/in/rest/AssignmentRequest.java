package dev.processplatform.task.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * O responsável novo da tarefa: uma pessoa ({@code person}, pelo ID interno),
 * um papel do workspace ({@code role}, pelo ID) ou qualquer membro com a
 * permissão ({@code anyone}, sem {@code id}).
 */
public record AssignmentRequest(
    @NotNull @Pattern(regexp = "person|role|anyone") @Schema(enumeration = {
        "person", "role", "anyone"}) String kind,
    @Schema(nullable = true,
        description = "O ID da pessoa ou do papel; ausente em anyone") String id) {

  private static final String ID_NEEDED = "Informe o id da pessoa ou do"
      + " papel.";
  private static final String NO_ID_FOR_ANYONE = "A tarefa de qualquer membro"
      + " não leva id.";

  TaskAssignee toAssignee() {
    boolean hasId = id != null && !id.isBlank();
    if ("anyone".equals(kind)) {
      if (hasId) {
        throw TaskError.invalidInput(NO_ID_FOR_ANYONE);
      }
      return TaskAssignee.anyone();
    }
    if (!hasId) {
      throw TaskError.invalidInput(ID_NEEDED);
    }
    if ("person".equals(kind)) {
      return TaskAssignee.person(new PersonId(id));
    }
    return TaskAssignee.role(new RoleId(id));
  }
}
