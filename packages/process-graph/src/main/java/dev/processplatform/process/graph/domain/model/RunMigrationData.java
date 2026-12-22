package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Confere os dados que uma execução migrada leva contra a versão de destino:
 * para cada etapa que tem dado levado, os valores são conferidos contra os
 * campos dessa mesma etapa no destino, com a regra que a execução usa ao
 * receber um formulário.
 *
 * <p>
 * WHY: a regra de valor por tipo ({@link RunFieldValues}) é do próprio
 * processo; repetir a conferência na migração deixaria dois critérios, e uma
 * execução migrada aceitaria valor que a execução nova recusaria.
 */
public final class RunMigrationData {

  public static final String INVALID = "data_invalid";
  public static final String MISSING = "data_missing";

  /** Uma etapa com campos recusados, e os nomes deles, por código. */
  public record Problem(String step, String code, List<String> fields) {

    public Problem {
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(code, "code");
      fields = List.copyOf(fields);
    }
  }

  private RunMigrationData() {
  }

  /**
   * Os problemas dos dados levados. Etapa levada que não existe no destino
   * não entra aqui: quem mapeia os nós já a descartou com aviso.
   */
  public static List<Problem> check(RunLevel target,
      Map<String, RunStepData> carried) {
    Objects.requireNonNull(target, "target");
    List<Problem> problems = new ArrayList<>();
    for (Map.Entry<String, RunStepData> entry : carried.entrySet()) {
      Optional<RunStep> step = target.step(entry.getKey());
      if (step.isEmpty()) {
        continue;
      }
      RunFieldValues.Check check = RunFieldValues.check(
          step.get().formFields(), entry.getValue().values());
      if (!check.invalid().isEmpty()) {
        problems.add(new Problem(entry.getKey(), INVALID, check.invalid()));
      }
      if (!check.missing().isEmpty()) {
        problems.add(new Problem(entry.getKey(), MISSING, check.missing()));
      }
    }
    return List.copyOf(problems);
  }
}
