package dev.processplatform.run.core.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import dev.processplatform.process.graph.domain.model.Interpreter;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunStep;

/**
 * Confere o mapa de nós de um plano contra as duas versões. Cada problema
 * leva o código do erro que a camada de entrada devolveria.
 *
 * <p>
 * WHY: um nó de espera permitida na origem precisa de um destino que também
 * aceite a retomada e espere do mesmo jeito; senão a execução migrada
 * ficaria parada num nó que a versão nova não sabe retomar.
 */
public final class MigrationMapCheck {

  public record Problem(String source, MigrationError.Code code,
      String message) {
  }

  private MigrationMapCheck() {
  }

  public static List<Problem> check(MigrationPlan plan, RunLevel from,
      RunLevel to, Interpreter interpreter) {
    List<Problem> problems = new ArrayList<>();
    Map<String, String> sourceOfTarget = new TreeMap<>();
    for (Map.Entry<String, String> entry : new TreeMap<>(plan.nodeMap())
        .entrySet()) {
      checkEntry(entry.getKey(), entry.getValue(), from, to, interpreter,
          problems);
      String earlier = sourceOfTarget.putIfAbsent(entry.getValue(),
          entry.getKey());
      if (earlier != null) {
        problems
            .add(new Problem(entry.getKey(), MigrationError.Code.PLAN_INVALID,
                "Os nós " + earlier + " e " + entry.getKey()
                    + " vão para o mesmo destino."));
      }
    }
    return List.copyOf(problems);
  }

  private static void checkEntry(String source, String target, RunLevel from,
      RunLevel to, Interpreter interpreter, List<Problem> problems) {
    Optional<RunStep> origin = from.step(source);
    Optional<RunStep> destination = to.step(target);
    if (origin.isEmpty()) {
      problems.add(new Problem(source, MigrationError.Code.PLAN_INVALID,
          "O nó de origem não existe nesta versão."));
      return;
    }
    if (destination.isEmpty()) {
      problems.add(new Problem(source, MigrationError.Code.PLAN_INVALID,
          "O nó de destino não existe na versão de destino."));
      return;
    }
    if (MigrationResumeProbe.refusal(interpreter, from, source).isPresent()) {
      return;
    }
    Optional<RunRefusal> refusal = MigrationResumeProbe.refusal(interpreter,
        to, target);
    if (refusal.isPresent()) {
      problems.add(new Problem(source,
          MigrationError.Code.TARGET_NOT_RESUMABLE,
          refusal.get().message()));
      return;
    }
    if (origin.get().waiting() != destination.get().waiting()) {
      problems.add(new Problem(source, MigrationError.Code.PLAN_INVALID,
          "O destino espera de outro jeito que a origem."));
    }
  }
}
