package dev.processplatform.run.core.domain.model;

import dev.processplatform.process.graph.domain.model.FieldVerdict;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import dev.processplatform.run.core.RunError;

/**
 * O que os vereditos deixam o {@code confirm} fazer (ADR 0054): o recusado e o
 * sem resposta que bloqueia o impedem, a não ser pela exceção; o que passa sem
 * resposta fica marcado.
 */
final class FieldVerdicts {

  private static final String UNAVAILABLE = "A API que confere este campo não"
      + " respondeu.";
  private static final String NOTHING_BARRED = "Não há campo barrado para a"
      + " exceção passar.";

  private FieldVerdicts() {
  }

  /** O que fica registrado do {@code confirm} aceito. */
  record Judged(List<String> notChecked, Optional<CheckOverride> override) {
  }

  static Judged judge(List<PendingCheck> pending, ResolutionChecks checks,
      Optional<String> justification) {
    List<RunError.Field> barred = new ArrayList<>();
    List<String> notChecked = new ArrayList<>();
    for (PendingCheck check : pending) {
      FieldVerdict verdict = checks.verdicts().get(check.address());
      if (verdict == null) {
        throw new IllegalStateException(
            "resolução sem o veredito do campo " + check.address());
      }
      if (verdict == FieldVerdict.REFUSED) {
        barred.add(
            new RunError.Field(check.address(), check.check().message()));
      }
      if (verdict == FieldVerdict.UNAVAILABLE) {
        notChecked.add(check.address());
        if (check.check().blocksWhenUnavailable()) {
          barred.add(new RunError.Field(check.address(), UNAVAILABLE));
        }
      }
    }
    if (justification.isEmpty()) {
      if (!barred.isEmpty()) {
        throw RunError.fieldCheckRefused(barred);
      }
      return new Judged(notChecked, Optional.empty());
    }
    if (barred.isEmpty()) {
      throw RunError.invalidInput(NOTHING_BARRED);
    }
    return new Judged(notChecked, Optional.of(new CheckOverride(
        justification.get(),
        barred.stream().map(RunError.Field::name).toList())));
  }
}
