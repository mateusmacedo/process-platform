package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * As regras que a execução calcula sozinha, como o {@code engine-rules.ts}
 * do painel: a decisão automática pelas condições das saídas e as entradas e
 * saídas do subprocesso.
 */
public final class RunRules {

  public static final String UNDECIDED = "rule-undecided";
  static final String INPUTS_NOT_EVALUATED = "inputs-not-evaluated";
  static final String OUTPUTS_NOT_EVALUATED = "outputs-not-evaluated";

  private static final Set<NodeKind> RULE_KINDS = Set.of(NodeKind.DECISION,
      NodeKind.INCLUSIVE_SPLIT);
  private static final String NO_EXIT_MET = "Nenhuma condição foi atendida.";
  private static final String LEFT_TO_PERSON = "A escolha ficou com uma "
      + "pessoa.";
  private static final String EXIT_SEPARATOR = ", ";

  private RunRules() {
  }

  /** As saídas com a condição atendida, ou o motivo de não saber quais. */
  private record MetExits(List<RunStep.Exit> exits, String problem) {
  }

  /** Os dados calculados e os que não puderam ser, com o motivo de cada. */
  private record Mapped(Map<String, Object> values, List<String> problems) {
  }

  /**
   * Resolve a decisão automática pelas condições das saídas: a decisão
   * segue pela primeira atendida; a inclusiva, por todas; sem nenhuma, pela
   * saída padrão. Devolve {@code false} quando a etapa não decide sozinha.
   *
   * <p>
   * WHY: quando nenhuma saída serve, ou uma condição não pode ser
   * calculada, a ficha para e a escolha fica com uma pessoa, com o motivo na
   * trilha (ADR 0019). Seguir por um caminho qualquer esconderia o erro;
   * travar pararia o processo.
   */
  static boolean decideByRule(RunFlow flow, RunPlace place) {
    RunStep step = place.step();
    if (!step.automatic() || !RULE_KINDS.contains(step.kind())) {
      return false;
    }
    MetExits met = metExits(flow, place);
    if (met.problem() != null) {
      leaveToPerson(flow, place, met.problem() + " " + LEFT_TO_PERSON);
      return true;
    }
    List<RunStep.Exit> chosen = chosenOf(step, met.exits());
    RunStep.Exit fallback = fallbackOf(step);
    boolean byDefault = chosen.isEmpty() && fallback != null;
    if (byDefault) {
      chosen = List.of(fallback);
    }
    if (chosen.isEmpty()) {
      leaveToPerson(flow, place, NO_EXIT_MET + " " + LEFT_TO_PERSON);
      return true;
    }
    follow(flow, place, chosen, byDefault);
    return true;
  }

  /**
   * Prepara o subprocesso que vai começar: calcula as entradas com os dados
   * do nível de fora e apaga o que uma passagem anterior deixou dentro dele,
   * para a nova passagem não ler dado velho.
   */
  static void enterWithInputs(RunFlow flow, RunPlace place) {
    Scope scope = RunExpressions.scopeOf(place.level(), place.scope(),
        flow.data());
    Mapped mapped = mapValues(flow, place.step().dataInputs(), scope);
    flow.forgetWithin(place.ref());
    flow.keep(place.ref(),
        new RunStepData(Map.of(), null, null, mapped.values()));
    flow.addEffect(new RunEffect.SubprocessEntered(place.ref(),
        place.step().name(), mapped.values()));
    notice(flow, place, INPUTS_NOT_EVALUATED, "Entradas não calculadas.",
        mapped.problems());
  }

  /**
   * Registra o fim do subprocesso e calcula as saídas com os dados de dentro
   * dele, que passam a valer no nível de fora como dados do bloco.
   */
  static void leaveWithOutputs(RunFlow flow, RunPlace place) {
    RunStep step = place.step();
    List<RunStep.Mapping> mappings = step.dataOutputs();
    if (mappings.isEmpty()) {
      flow.addEffect(new RunEffect.SubprocessFinished(place.ref(), step.name(),
          Map.of()));
      return;
    }
    Scope scope = RunExpressions.scopeOf(step.inner(), place.ref(),
        flow.data());
    Mapped mapped = mapValues(flow, mappings, scope);
    RunStepData before = flow.data().get(place.ref());
    Map<String, Object> inputs = before == null ? Map.of() : before.inputs();
    flow.keep(place.ref(),
        new RunStepData(mapped.values(), null, null, inputs));
    flow.addEffect(new RunEffect.SubprocessFinished(place.ref(), step.name(),
        mapped.values()));
    notice(flow, place, OUTPUTS_NOT_EVALUATED, "Saídas não calculadas.",
        mapped.problems());
  }

  /**
   * Registra o fim da execução filha e calcula as saídas com o que as
   * expressões dela leem ({@code offered}, pela chave do bloco), como as do
   * subprocesso embutido com os dados de dentro (ADR 0043); as entradas que
   * a etapa recebeu ficam com ela, e a saída também as lê.
   */
  static void leaveChild(RunFlow flow, RunPlace place,
      Map<String, Map<String, Object>> offered) {
    RunStep step = place.step();
    RunStepData before = flow.data().get(place.ref());
    Map<String, Object> inputs = before == null ? Map.of() : before.inputs();
    Map<String, Object> readable = flow.plan().semantics()
        .childOutputsReadInputs() ? inputs : Map.of();
    Mapped mapped = mapValues(flow, step.dataOutputs(),
        new Scope(offered, readable));
    flow.keep(place.ref(),
        new RunStepData(mapped.values(), null, null, inputs));
    flow.addEffect(new RunEffect.SubprocessFinished(place.ref(), step.name(),
        mapped.values()));
    notice(flow, place, OUTPUTS_NOT_EVALUATED, "Saídas não calculadas.",
        mapped.problems());
  }

  private static MetExits metExits(RunFlow flow, RunPlace place) {
    RunStep step = place.step();
    Scope scope = RunExpressions.scopeOf(place.level(), place.scope(),
        flow.data());
    String defaultId = step.defaultExitId();
    List<RunStep.Exit> met = new ArrayList<>();
    for (RunStep.Exit exit : step.exits()) {
      if (exit.id().equals(defaultId) || exit.condition() == null) {
        continue;
      }
      RunExpressions.Computed result = RunExpressions
          .rule(flow.expressions(), exit.condition(), scope);
      if (!result.ok()) {
        return new MetExits(List.of(), exit.name() + ": " + result.problem());
      }
      if (Boolean.TRUE.equals(result.value())) {
        met.add(exit);
      }
    }
    return new MetExits(met, null);
  }

  private static List<RunStep.Exit> chosenOf(RunStep step,
      List<RunStep.Exit> met) {
    if (step.kind() == NodeKind.DECISION && !met.isEmpty()) {
      return List.of(met.get(0));
    }
    return met;
  }

  private static RunStep.Exit fallbackOf(RunStep step) {
    String defaultId = step.defaultExitId();
    for (RunStep.Exit exit : step.exits()) {
      if (exit.id().equals(defaultId)) {
        return exit;
      }
    }
    return null;
  }

  private static void follow(RunFlow flow, RunPlace place,
      List<RunStep.Exit> chosen, boolean byDefault) {
    List<RunEffect.ExitTaken> taken = new ArrayList<>();
    List<String> names = new ArrayList<>();
    for (RunStep.Exit exit : chosen) {
      String condition = byDefault ? null : exit.condition();
      taken.add(new RunEffect.ExitTaken(exit.id(), exit.name(), condition));
      names.add(exit.name());
    }
    flow.addEffect(new RunEffect.DecisionTaken(place.ref(), place.step().name(),
        taken, byDefault));
    flow.keep(place.ref(),
        RunStepData.of(Map.of(), String.join(EXIT_SEPARATOR, names), null));
    for (RunStep.Exit exit : chosen) {
      flow.depart(place, exit);
    }
  }

  private static void leaveToPerson(RunFlow flow, RunPlace place,
      String reason) {
    flow.addEffect(new RunEffect.DecisionLeftToPerson(place.ref(),
        place.step().name(), reason));
    flow.open(place);
  }

  private static Mapped mapValues(RunFlow flow,
      List<RunStep.Mapping> mappings, Scope scope) {
    Map<String, Object> values = new LinkedHashMap<>();
    List<String> problems = new ArrayList<>();
    for (RunStep.Mapping mapping : mappings) {
      RunExpressions.Computed result = RunExpressions
          .value(flow.expressions(), mapping.expression(), scope);
      if (result.ok()) {
        values.put(mapping.key(), result.value());
      } else {
        problems.add(mapping.key() + ": " + result.problem());
      }
    }
    return new Mapped(values, problems);
  }

  static void notice(RunFlow flow, RunPlace place, String code,
      String summary, List<String> problems) {
    if (problems.isEmpty()) {
      return;
    }
    String message = summary + " " + String.join(" ", problems);
    flow.addEffect(new RunEffect.NodeProblem(place.ref(), place.step().name(),
        code, message));
  }
}
