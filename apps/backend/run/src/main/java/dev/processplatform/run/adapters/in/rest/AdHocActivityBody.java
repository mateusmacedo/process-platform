package dev.processplatform.run.adapters.in.rest;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.run.core.RunError;
import dev.processplatform.run.core.domain.model.AdHocCommand;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.TaskCandidate;
import dev.processplatform.run.core.domain.model.TaskCandidates;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A tarefa avulsa que quem conduz a execução pede (ADR 0043): o nome, as
 * instruções, o prazo, que só informa, e quem pode assumi-la. Sem candidatos,
 * a tarefa é de ninguém até quem distribui as tarefas indicar alguém.
 */
public record AdHocActivityBody(
    @NotBlank @Size(max = AdHocCommand.MAX_NAME) String name,
    @Schema(nullable = true) @Size(
        max = AdHocCommand.MAX_INSTRUCTIONS) String instructions,
    @Schema(nullable = true, format = "date-time",
        description = "O prazo, em ISO-8601 com UTC, como"
            + " 2026-12-28T21:00:00Z") String dueAt,
    @Schema(nullable = true) @Size(
        max = AdHocCommand.MAX_CANDIDATES) List<@NotNull @Valid Candidate> candidates) {

  private static final String INVALID_DUE_DATE = "O prazo precisa ser"
      + " ISO-8601 em UTC, como 2026-12-28T21:00:00Z.";

  /**
   * Quem pode assumir a tarefa: uma pessoa ({@code person}, pelo ID interno),
   * um papel do workspace ({@code role}), um grupo, um cargo ou uma unidade do
   * diretório.
   */
  @Schema(name = "AdHocCandidate")
  public record Candidate(
      @NotNull @Pattern(
          regexp = "person|role|group|position|unit") @Schema(enumeration = {
              "person", "role", "group", "position", "unit"}) String kind,
      @NotBlank @Size(max = 200) String id) {

    private TaskCandidate toCandidate() {
      return new TaskCandidate(TaskCandidate.Kind.of(kind), id);
    }
  }

  AdHocCommand.Open toCommand(IdempotencyKey requestId) {
    List<Candidate> chosen = candidates == null ? List.of() : candidates;
    return new AdHocCommand.Open(requestId, name,
        Optional.ofNullable(instructions), dueDate(),
        new TaskCandidates(
            chosen.stream().map(Candidate::toCandidate).toList()));
  }

  private Optional<Instant> dueDate() {
    if (dueAt == null || dueAt.isBlank()) {
      return Optional.empty();
    }
    try {
      return Optional.of(Instant.parse(dueAt));
    } catch (DateTimeParseException error) {
      throw RunError.invalidInput(INVALID_DUE_DATE);
    }
  }
}
