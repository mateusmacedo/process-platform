package dev.playground.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * As ações sobre uma etapa parada, como o {@code engine-steps.ts} do painel:
 * concluir, escolher por onde seguir e acionar uma exceção presa. Cada uma
 * confere o que a etapa aceita, registra o efeito, guarda o que a etapa
 * produziu e leva as fichas adiante.
 */
final class RunActions {

  private static final String EXIT_SEPARATOR = ", ";

  private RunActions() {
  }

  /** Conclui a etapa e segue pela primeira saída. */
  static InterpreterResult complete(RunTarget target,
      Map<String, Object> values, String note, RunEffect.ResolvedBy by) {
    RunRefusal refusal = resolutionRefusal(target,
        RunStep.Resolution.COMPLETE);
    if (refusal != null) {
      return refused(refusal);
    }
    RunStep step = target.step();
    RunFieldValues.Check check = RunFieldValues.check(step.fields(), values);
    if (!check.ok()) {
      return refused(check.refusal());
    }
    String cleanNote = cleanText(note);
    RunEffect effect = new RunEffect.StepResolved(target.place().ref(),
        step.name(), by, List.of(), check.entries(), cleanNote);
    List<RunStep.Way> ways = new ArrayList<>();
    ways.add(step.firstExit());
    return moveOn(target, effect, ways, true,
        RunStepData.of(check.data(), null, cleanNote));
  }

  /**
   * Segue pelas saídas escolhidas: uma só, ou uma ou mais na decisão
   * inclusiva. Rejeitar pede o motivo na observação.
   */
  static InterpreterResult choose(RunTarget target, List<String> exitIds,
      Map<String, Object> values, String note, RunEffect.ResolvedBy by) {
    RunStep step = target.step();
    RunRefusal refusal = resolutionRefusal(target, RunStep.Resolution.CHOOSE);
    if (refusal == null) {
      refusal = exitIdsRefusal(step, exitIds);
    }
    if (refusal != null) {
      return refused(refusal);
    }
    List<RunStep.Exit> chosen = chosenOf(step, exitIds);
    String cleanNote = cleanText(note);
    if (rejects(chosen) && cleanNote == null) {
      return refused(RunRefusal.NOTE_REQUIRED);
    }
    RunFieldValues.Check check = RunFieldValues.check(step.fields(), values);
    if (!check.ok()) {
      return refused(check.refusal());
    }
    List<RunEffect.ExitTaken> taken = new ArrayList<>();
    List<String> names = new ArrayList<>();
    for (RunStep.Exit exit : chosen) {
      taken.add(new RunEffect.ExitTaken(exit.id(), exit.name(), null));
      names.add(exit.name());
    }
    String exitNames = String.join(EXIT_SEPARATOR, names);
    RunEffect effect = new RunEffect.StepResolved(target.place().ref(),
        step.name(), by, taken, check.entries(), cleanNote);
    return moveOn(target, effect, new ArrayList<>(chosen), true,
        RunStepData.of(check.data(), exitNames, cleanNote));
  }

  /**
   * Aciona uma exceção presa à etapa ativa ou ao subprocesso em andamento:
   * se interrompe, a ficha (e as de dentro do subprocesso) sai; se não, ela
   * fica e um caminho a mais se abre.
   */
  static InterpreterResult raise(RunTarget target, String boundaryId,
      String note) {
    if (target.token().state() == RunToken.State.WAITING) {
      return refused(RunRefusal.NOT_ACTIONABLE);
    }
    RunStep step = target.step();
    RunStep.Boundary boundary = step.boundary(boundaryId);
    if (boundary == null) {
      return refused(RunRefusal.UNKNOWN_EVENT);
    }
    RunEffect effect = new RunEffect.ExceptionRaised(target.place().ref(),
        step.name(), boundary.id(), boundary.name(), boundary.interrupting(),
        cleanText(note));
    List<RunStep.Way> ways = new ArrayList<>();
    ways.add(boundary);
    return moveOn(target, effect, ways, boundary.interrupting(), null);
  }

  /** Texto opcional sem espaços nas pontas; vazio conta como ausente. */
  static String cleanText(String text) {
    return RunStep.filled(text);
  }

  private static InterpreterResult moveOn(RunTarget target,
      RunEffect effect, List<RunStep.Way> ways, boolean consume,
      RunStepData stepData) {
    RunFlow flow = RunFlow.open(target.plan(), target.state(),
        target.expressions());
    RunToken token = target.token();
    RunPlace place = target.place();
    if (consume) {
      flow.removeTokens(item -> item.id().equals(token.id())
          || RunRefs.isWithin(item.ref(), token.ref()));
    }
    flow.addEffect(effect);
    if (stepData != null) {
      flow.keep(place.ref(), stepData);
    }
    for (RunStep.Way way : ways) {
      flow.depart(place, way);
    }
    return RunSettle.conclude(flow);
  }

  private static RunRefusal resolutionRefusal(RunTarget target,
      RunStep.Resolution expected) {
    RunStep.Resolution resolution = target.step().resolution();
    boolean pending = target.token().state() == RunToken.State.PENDING;
    if (!pending || resolution == null) {
      return RunRefusal.NOT_ACTIONABLE;
    }
    if (resolution == expected) {
      return null;
    }
    return expected == RunStep.Resolution.COMPLETE
        ? RunRefusal.CHOICE_EXPECTED
        : RunRefusal.NOTHING_TO_CHOOSE;
  }

  private static RunRefusal exitIdsRefusal(RunStep step,
      List<String> exitIds) {
    Set<String> ids = new LinkedHashSet<>(exitIds);
    boolean many = step.allowsManyChoices();
    if (ids.isEmpty()) {
      return many ? RunRefusal.SOME_EXIT_NEEDED : RunRefusal.ONE_EXIT_ONLY;
    }
    if (ids.size() > 1 && !many) {
      return RunRefusal.ONE_EXIT_ONLY;
    }
    for (String id : ids) {
      if (!offers(step, id)) {
        return RunRefusal.INVALID_EXIT;
      }
    }
    return null;
  }

  private static boolean offers(RunStep step, String exitId) {
    for (RunStep.Exit exit : step.choices()) {
      if (exit.id().equals(exitId)) {
        return true;
      }
    }
    return false;
  }

  /** As saídas escolhidas, na ordem da tela. */
  private static List<RunStep.Exit> chosenOf(RunStep step,
      List<String> exitIds) {
    List<RunStep.Exit> chosen = new ArrayList<>();
    for (RunStep.Exit exit : step.choices()) {
      if (exitIds.contains(exit.id())) {
        chosen.add(exit);
      }
    }
    return chosen;
  }

  private static boolean rejects(List<RunStep.Exit> chosen) {
    for (RunStep.Exit exit : chosen) {
      if (exit.meaning() == PortMeaning.REJECTED) {
        return true;
      }
    }
    return false;
  }

  private static InterpreterResult refused(RunRefusal refusal) {
    return new InterpreterResult.Refused(refusal);
  }
}
