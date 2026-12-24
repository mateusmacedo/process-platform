package dev.processplatform.task.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.domain.model.GroupId;
import dev.processplatform.task.core.domain.model.GroupKind;
import dev.processplatform.task.core.domain.model.GroupRef;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Os candidatos novos da tarefa, todos de uma vez: qualquer um deles a assume.
 * Os repetidos contam uma vez, e {@code anyone} vem sozinho.
 */
public record AssignmentRequest(
    @NotNull @Size(min = 1,
        max = TaskCandidates.MAX) List<@NotNull @Valid CandidateRequest> candidates) {

  private static final String ID_NEEDED = "Informe o id da pessoa, do papel,"
      + " do grupo, do cargo ou da unidade.";
  private static final String NO_ID_FOR_ANYONE = "A tarefa de qualquer membro"
      + " não leva id.";

  /**
   * Um candidato: uma pessoa ({@code person}, pelo ID interno), um papel do
   * workspace ({@code role}, pelo ID), um agrupamento do diretório
   * ({@code group}, {@code position} ou {@code unit}, pelo ID) ou qualquer
   * membro com a permissão ({@code anyone}, sem {@code id}).
   */
  public record CandidateRequest(
      @NotNull @Pattern(
          regexp = "person|role|group|position|unit|anyone") @Schema(
              enumeration = {
                  "person", "role", "group", "position", "unit",
                  "anyone"}) String kind,
      @Schema(nullable = true,
          description = "O ID da pessoa, do papel ou do agrupamento; ausente"
              + " em anyone") String id) {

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
      if ("role".equals(kind)) {
        return TaskAssignee.role(new RoleId(id));
      }
      return TaskAssignee.group(
          new GroupRef(GroupKind.of(kind).orElseThrow(), new GroupId(id)));
    }
  }

  TaskCandidates toCandidates() {
    List<TaskAssignee> assignees = new ArrayList<>();
    for (CandidateRequest candidate : candidates) {
      assignees.add(candidate.toAssignee());
    }
    return new TaskCandidates(assignees);
  }
}
