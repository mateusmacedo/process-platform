package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.Interpreter;
import dev.processplatform.process.graph.domain.model.InterpreterResult;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunRefusal;

/**
 * Pergunta ao próprio interpretador se uma etapa aceita a retomada, pela
 * API pública {@code Interpreter.resume}. A análise e a validação do plano
 * usam a mesma resposta que a execução nova daria.
 *
 * <p>
 * WHY: as regras de retomada (tipo de espera, bloco, ramo paralelo,
 * semântica) são package-private no {@code process-graph}. Reescrevê-las
 * aqui deixaria duas cópias que divergem; a sonda usa a regra única.
 */
final class MigrationResumeProbe {

  private static final String PROBE_TOKEN = "token-1";
  private static final int PROBE_NEXT_TOKEN = 2;

  private MigrationResumeProbe() {
  }

  /** A recusa da etapa, ou vazio se ela aceita a retomada nesse nível. */
  static Optional<RunRefusal> refusal(Interpreter interpreter, RunLevel level,
      String step) {
    ResumeEntry entry = new ResumeEntry(step, PROBE_TOKEN, PROBE_NEXT_TOKEN,
        List.of(), Map.of(), Map.of(), null, Instant.EPOCH, null);
    return switch (interpreter.resume(level, entry)) {
      case InterpreterResult.Accepted accepted -> Optional.empty();
      case InterpreterResult.Refused(RunRefusal refusal) ->
        Optional.of(refusal);
    };
  }
}
