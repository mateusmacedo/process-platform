package dev.processplatform.run.adapters.in.rest;

import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.TaskAssignee;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * O responsável da tarefa reaberta pela reatribuição, no formato da
 * reatribuição de tarefa do {@code task}: uma pessoa ({@code person}, pelo ID
 * interno), um papel do workspace ({@code role}, pelo ID) ou qualquer membro
 * com a permissão ({@code anyone}, sem {@code id}).
 */
public record ResolutionAssignee(
    @NotNull @Pattern(regexp = "person|role|anyone") @Schema(enumeration = {
        "person", "role", "anyone"}) String kind,
    @Schema(nullable = true,
        description = "O ID da pessoa ou do papel; ausente em anyone") @Size(
            max = 200) String id) {

  private static final String ANYONE = "anyone";
  private static final String ID_NEEDED = "Informe o id da pessoa ou do"
      + " papel.";
  private static final String NO_ID_FOR_ANYONE = "A tarefa de qualquer membro"
      + " não leva id.";

  /** O responsável; vazio na tarefa de qualquer membro. */
  Optional<TaskAssignee> toAssignee() {
    boolean hasId = id != null && !id.isBlank();
    if (ANYONE.equals(kind)) {
      if (hasId) {
        throw RunError.invalidInput(NO_ID_FOR_ANYONE);
      }
      return Optional.empty();
    }
    if (!hasId) {
      throw RunError.invalidInput(ID_NEEDED);
    }
    TaskAssignee.Kind form = "person".equals(kind)
        ? TaskAssignee.Kind.PERSON
        : TaskAssignee.Kind.ROLE;
    return Optional.of(new TaskAssignee(form, id));
  }
}
