package dev.processplatform.run.core.domain.model;

import java.util.List;

import dev.processplatform.process.graph.domain.model.ResumeEntry.BoundaryDue;
import dev.processplatform.process.graph.domain.model.RunStep;

/**
 * Os vencimentos dos relógios das bordas que a execução migrada leva para a
 * versão de destino, com o id que a borda tem nas duas versões.
 *
 * <p>
 * WHY: o relógio que corre arma no mesmo instante, para a migração não
 * recomeçar a contagem. A borda por tempo que não está armada já disparou, e
 * vai sem instante, para não disparar de novo. A que se repete leva também o
 * ciclo, com a ocorrência em curso e o começo da contagem, para a execução nova
 * seguir a mesma série.
 */
final class MigrationBoundaryDues {

  private MigrationBoundaryDues() {
  }

  /**
   * NOTE: a versão de origem em que o tempo da borda não disparava sozinho não
   * manda nada, e as bordas do destino armam do começo.
   */
  static List<BoundaryDue> of(RunMigrationAnalyzer.Input input,
      Activation activation) {
    if (!input.from().semantics().boundaryTimersFire()) {
      return List.of();
    }
    List<ArmedBoundary> armed = ArmedBoundary.of(activation.id(),
        input.run().boundaries());
    return input.from().stepAt(activation.step()).stream()
        .flatMap(step -> step.boundaries().stream())
        .filter(RunStep.Boundary::hasClock)
        .map(boundary -> dueOf(armed, boundary.id())).toList();
  }

  private static BoundaryDue dueOf(List<ArmedBoundary> armed,
      String boundary) {
    return armed.stream()
        .filter(one -> one.boundary().id().equals(boundary)
            && one.dueAt().isPresent())
        .findFirst()
        .map(one -> new BoundaryDue(boundary, one.dueAt().orElseThrow(),
            one.cycle().map(BoundaryCycle::timer).orElse(null)))
        .orElseGet(() -> new BoundaryDue(boundary, null));
  }
}
