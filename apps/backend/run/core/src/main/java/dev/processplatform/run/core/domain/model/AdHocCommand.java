package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.RunError;

/**
 * O que quem conduz a execução pede sobre uma tarefa avulsa, que não está no
 * desenho do processo: abrir uma ou cancelar uma aberta (ADR 0043). O
 * {@code requestId} é a {@code Idempotency-Key} do pedido, que o motor usa
 * para não aplicar o mesmo pedido duas vezes.
 */
public sealed interface AdHocCommand {

  int MAX_NAME = 200;
  int MAX_INSTRUCTIONS = 5000;
  int MAX_CANDIDATES = 20;

  IdempotencyKey requestId();

  /**
   * A tarefa pedida: o nome, as instruções, o prazo, que só informa, e quem
   * pode assumi-la. Sem candidatos, a tarefa é de ninguém até quem distribui
   * as tarefas indicar alguém.
   */
  record Open(IdempotencyKey requestId, String name,
      Optional<String> instructions, Optional<Instant> dueAt,
      TaskCandidates candidates) implements AdHocCommand {

    private static final String NO_NAME = "Informe o nome da tarefa.";
    private static final String LONG_NAME = "O nome da tarefa passa de "
        + MAX_NAME + " caracteres.";
    private static final String LONG_INSTRUCTIONS = "As instruções passam de "
        + MAX_INSTRUCTIONS + " caracteres.";
    private static final String MANY_CANDIDATES = "A tarefa aceita até "
        + MAX_CANDIDATES + " candidatos.";
    private static final String REPEATED = "O mesmo candidato aparece duas"
        + " vezes.";

    public Open {
      Objects.requireNonNull(requestId, "requestId");
      name = Objects.requireNonNull(name, "name").strip();
      instructions = Texts.optional(instructions).map(String::strip);
      Objects.requireNonNull(dueAt, "dueAt");
      Objects.requireNonNull(candidates, "candidates");
      requireInput(!name.isEmpty(), NO_NAME);
      requireInput(name.length() <= MAX_NAME, LONG_NAME);
      requireInput(instructions
          .filter(text -> text.length() > MAX_INSTRUCTIONS).isEmpty(),
          LONG_INSTRUCTIONS);
      List<TaskCandidate> all = candidates.all();
      requireInput(all.size() <= MAX_CANDIDATES, MANY_CANDIDATES);
      requireInput(new HashSet<>(all).size() == all.size(), REPEATED);
    }

    private static void requireInput(boolean valid, String message) {
      if (!valid) {
        throw RunError.invalidInput(message);
      }
    }
  }

  /** O cancelamento da tarefa avulsa aberta na ativação dada. */
  record Cancel(IdempotencyKey requestId, ActivationId activation)
      implements
        AdHocCommand {

    public Cancel {
      Objects.requireNonNull(requestId, "requestId");
      Objects.requireNonNull(activation, "activation");
    }
  }
}
