package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * As ações sobre uma etapa parada, como o {@code engine-steps.ts} do painel:
 * concluir, escolher por onde seguir, vencer o prazo e acionar uma exceção
 * presa. Cada uma confere o que a etapa aceita, registra o efeito, guarda o
 * que a etapa produziu e leva as fichas adiante.
 */
final class RunActions {

  private static final String EXIT_SEPARATOR = ", ";

  private RunActions() {
  }

  /**
   * Conclui a etapa e segue pela primeira saída; na ficha falha, confirma o
   * erro sem captura.
   */
  static InterpreterResult complete(RunTarget target,
      Map<String, Object> values, String note, RunEffect.ResolvedBy by) {
    boolean failed = target.token().state() == RunToken.State.FAILED
        && !target.step().closesCycle() && !target.step().repeats();
    if (failed && by == RunEffect.ResolvedBy.PERSON) {
      return RunErrors.confirm(target, cleanText(note));
    }
    RunRefusal refusal = resolutionRefusal(target,
        RunStep.Resolution.COMPLETE);
    if (refusal != null) {
      return refused(refusal);
    }
    RunStep step = target.step();
    RunFieldValues.Check check = RunFieldValues.check(step.formFields(),
        values, target.expressions());
    StructuredResults.check(check, step, values, by);
    if (!check.ok()) {
      return refused(check.refusal());
    }
    String cleanNote = cleanText(note);
    if (RunCollections.isItem(target)) {
      return RunCollections.completeItem(target, check, cleanNote, by);
    }
    if (RunRepetitions.isInstance(target)) {
      return RunRepetitions.answer(target, null, check, cleanNote, by);
    }
    RunEffect effect = new RunEffect.StepResolved(target.place().ref(),
        step.name(), by, List.of(), check.entries(), cleanNote);
    List<RunStep.Way> ways = new ArrayList<>();
    ways.add(step.firstExit());
    return moveOn(target, effect, ways, true, new RunStepData(check.data(),
        null, cleanNote, inputsOf(target)));
  }

  /**
   * A execução filha da etapa terminou (ADR 0043): as saídas declaradas são
   * calculadas com o que as expressões da filha leem, e a etapa segue pela
   * primeira saída. Com {@code error}, a filha terminou com um erro sem
   * captura, que sobe por esta etapa.
   */
  static InterpreterResult childFinished(RunTarget target,
      Map<String, Map<String, Object>> offered, RunError error) {
    boolean pending = target.token().state() == RunToken.State.PENDING;
    if (!pending || !target.step().runsAsChild()) {
      return refused(RunRefusal.NOT_ACTIONABLE);
    }
    RunFlow flow = RunFlow.open(target.plan(), target.state(),
        target.expressions());
    RunPlace place = target.place();
    String finished = target.token().id();
    flow.removeTokens(item -> item.id().equals(finished));
    if (error != null) {
      RunErrors.childFailed(flow, place, error);
      return RunSettle.conclude(flow);
    }
    RunRules.leaveChild(flow, place, offered);
    flow.depart(place, place.step().firstExit());
    return RunSettle.conclude(flow);
  }

  /** As entradas que o subprocesso recebeu ao começar, que a etapa mantém. */
  private static Map<String, Object> inputsOf(RunTarget target) {
    RunStepData before = target.state().data().get(target.place().ref());
    return before == null ? Map.of() : before.inputs();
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
    RunFieldValues.Check check = RunFieldValues.check(step.fields(), values,
        target.expressions());
    if (!check.ok()) {
      return refused(check.refusal());
    }
    if (RunRepetitions.isInstance(target)) {
      return RunRepetitions.answer(target, chosen.get(0), check, cleanNote,
          by);
    }
    return follow(target, chosen, check.entries(), check.data(), cleanNote,
        by);
  }

  /**
   * Segue pelo prazo expirado da etapa, sem valores nem observação: o prazo
   * venceu antes de alguém resolvê-la. Quem chama confere que a etapa tem
   * prazo válido ({@link RunStep#expiresByDeadline()}).
   */
  static InterpreterResult expire(RunTarget target) {
    if (target.token().state() != RunToken.State.PENDING) {
      return refused(RunRefusal.NOT_ACTIONABLE);
    }
    if (RunRepetitions.isInstance(target)) {
      return RunRepetitions.terminate(target, null,
          RunEffect.ResolvedBy.DEADLINE);
    }
    List<RunStep.Exit> expired = new ArrayList<>();
    for (RunStep.Exit exit : target.step().exits()) {
      if (exit.meaning() == PortMeaning.EXPIRED) {
        expired.add(exit);
      }
    }
    return follow(target, expired, List.of(), Map.of(), null,
        RunEffect.ResolvedBy.DEADLINE);
  }

  /**
   * Reabre a etapa de uma pessoa como ativação nova (ADR 0043): a ficha sai e
   * outra para na mesma etapa, com id novo, sem passar de novo pelo marco e
   * sem mudar os dados. O script roda de novo, com os dados de agora.
   */
  static InterpreterResult reopen(RunTarget target) {
    if (target.step().closesCycle()) {
      return RunTurns.startOver(target);
    }
    if (target.step().repeats()
        && target.token().state() == RunToken.State.FAILED) {
      return RunRepetitions.startOver(target);
    }
    RunRefusal refusal = attendedRefusal(target);
    if (refusal != null) {
      return refused(refusal);
    }
    if (RunRepetitions.isInstance(target)) {
      return RunRepetitions.reopen(target);
    }
    RunFlow flow = RunFlow.open(target.plan(), target.state(),
        target.expressions());
    String reopened = target.token().id();
    flow.removeTokens(item -> item.id().equals(reopened));
    RunToken after = target.step().isScript()
        ? RunScripts.run(flow, target.place())
        : flow.open(target.place());
    if (after != null) {
      flow.clocks().reopen(reopened, after);
    }
    return RunSettle.conclude(flow);
  }

  /**
   * Segue a etapa de uma pessoa sem os valores (ADR 0043): pela primeira
   * saída, na que conclui, ou pela escolhida, na que escolhe; os campos não
   * são conferidos, e a etapa fica sem dados preenchidos.
   */
  static InterpreterResult skip(RunTarget target, List<String> exitIds,
      String note) {
    RunRefusal refusal = attendedRefusal(target);
    if (refusal != null) {
      return refused(refusal);
    }
    RunStep step = target.step();
    String cleanNote = cleanText(note);
    if (RunRepetitions.isInstance(target)) {
      return exitIds.isEmpty()
          ? RunRepetitions.terminate(target, cleanNote,
              RunEffect.ResolvedBy.PERSON)
          : refused(RunRefusal.NOTHING_TO_CHOOSE);
    }
    if (step.resolution() == RunStep.Resolution.COMPLETE) {
      return skipToFirstExit(target, exitIds, cleanNote);
    }
    RunRefusal exitRefusal = exitIdsRefusal(step, exitIds);
    if (exitRefusal != null) {
      return refused(exitRefusal);
    }
    return follow(target, chosenOf(step, exitIds), List.of(), Map.of(),
        cleanNote, RunEffect.ResolvedBy.PERSON);
  }

  private static InterpreterResult skipToFirstExit(RunTarget target,
      List<String> exitIds, String note) {
    if (!exitIds.isEmpty()) {
      return refused(RunRefusal.NOTHING_TO_CHOOSE);
    }
    RunStep step = target.step();
    RunEffect effect = new RunEffect.StepResolved(target.place().ref(),
        step.name(), RunEffect.ResolvedBy.PERSON, List.of(), List.of(), note);
    List<RunStep.Way> ways = new ArrayList<>();
    ways.add(step.firstExit());
    return moveOn(target, effect, ways, true,
        new RunStepData(Map.of(), null, note, inputsOf(target)));
  }

  /**
   * Só a ficha pendente da tarefa humana, da aprovação, da etapa que espera
   * a execução filha, da que executa uma atividade do catálogo (incidentes
   * da atividade, ADR 0044) ou da que roda um script, fora de um "para cada",
   * reabre ou segue sem os valores.
   */
  private static RunRefusal attendedRefusal(RunTarget target) {
    boolean pending = target.token().state() == RunToken.State.PENDING;
    RunStep step = target.step();
    boolean runsActivity = ActivityBlocks.runsActivity(step.node(),
        target.plan().semantics());
    boolean reopens = step.isAttended() || step.runsAsChild() || runsActivity
        || step.isScript();
    if (!pending || !reopens || RunCollections.isItem(target)) {
      return RunRefusal.NOT_ACTIONABLE;
    }
    return null;
  }

  /**
   * Aciona uma exceção presa à etapa ativa ou ao subprocesso em andamento:
   * se interrompe, a ficha (e as de dentro do subprocesso) sai; se não, ela
   * fica e um caminho a mais se abre. A etapa que espera a execução filha
   * não aciona exceção: ela segue pelo fim da filha ou pela resolução do
   * incidente (ADR 0043). Na semântica em que a borda vale para a atividade
   * inteira, quem a aciona é {@link RunBoundaries}.
   */
  static InterpreterResult raise(RunTarget target, String boundaryId,
      String note) {
    if (target.plan().semantics().boundaryEndsWholeActivity()) {
      return RunBoundaries.raise(target, boundaryId, note);
    }
    RunToken.State state = target.token().state();
    boolean idle = state == RunToken.State.WAITING
        || state == RunToken.State.FAILED;
    if (idle || target.step().runsAsChild()) {
      return refused(RunRefusal.NOT_ACTIONABLE);
    }
    RunStep step = target.step();
    RunStep.Boundary boundary = step.boundary(boundaryId);
    if (boundary == null) {
      return refused(RunRefusal.UNKNOWN_EVENT);
    }
    if (boundary.thrownOnly()) {
      return refused(RunRefusal.THROWN_ONLY);
    }
    RunEffect effect = new RunEffect.ExceptionRaised(target.place().ref(),
        step.name(), boundary.id(), boundary.name(), boundary.interrupting(),
        cleanText(note));
    if (boundary.interrupting() && RunRepetitions.isInstance(target)) {
      return RunRepetitions.interrupt(target, boundary, effect);
    }
    List<RunStep.Way> ways = new ArrayList<>();
    ways.add(boundary);
    return moveOn(target, effect, ways, boundary.interrupting(), null);
  }

  /**
   * Segue pelas saídas, com os valores já conferidos ({@code entries} como a
   * trilha os mostra e {@code data} pela chave) e a observação limpa.
   */
  private static InterpreterResult follow(RunTarget target,
      List<RunStep.Exit> chosen, List<RunEffect.Entry> entries,
      Map<String, Object> data, String note, RunEffect.ResolvedBy by) {
    List<RunEffect.ExitTaken> taken = new ArrayList<>();
    List<String> names = new ArrayList<>();
    for (RunStep.Exit exit : chosen) {
      taken.add(new RunEffect.ExitTaken(exit.id(), exit.name(), null));
      names.add(exit.name());
    }
    String exitNames = String.join(EXIT_SEPARATOR, names);
    RunEffect effect = new RunEffect.StepResolved(target.place().ref(),
        target.step().name(), by, taken, entries, note);
    return moveOn(target, effect, new ArrayList<>(chosen), true,
        RunStepData.of(data, exitNames, note));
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
      RunEventRaces.decide(flow, place, token);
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
