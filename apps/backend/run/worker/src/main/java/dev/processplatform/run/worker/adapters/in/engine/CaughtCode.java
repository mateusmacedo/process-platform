package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;

import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunStep;

/**
 * Por que a borda capturou o erro ou a escalação: pelo código dele ou por
 * aceitar qualquer um, que a linha do tempo conta.
 *
 * <p>
 * WHY: sai do desenho, porque o efeito do interpretador traz só o código de
 * quem foi lançado. Na mesma borda, o código específico vale antes do genérico.
 */
final class CaughtCode {

  private CaughtCode() {
  }

  static boolean isAny(RunLevel plan, RunEffect.ErrorCaught caught) {
    return plan.stepAt(caught.step())
        .map(step -> step.boundary(caught.exception()))
        .filter(boundary -> isAny(boundary.catches(), caught.errorCode()))
        .isPresent();
  }

  static boolean isAny(RunLevel plan, RunEffect.EscalationCaught caught) {
    return plan.stepAt(caught.step())
        .map(step -> step.boundary(caught.exception()))
        .filter(boundary -> isAny(boundary.escalationCatches(),
            caught.escalationCode()))
        .isPresent();
  }

  private static boolean isAny(List<RunStep.Catch> catches, String code) {
    return catches.stream().noneMatch(
        caught -> caught.code() != null && caught.code().equals(code));
  }
}
