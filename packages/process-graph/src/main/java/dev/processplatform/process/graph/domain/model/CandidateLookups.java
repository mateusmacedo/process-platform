package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Evaluated;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * Calcula as expressões dos candidatos da etapa no momento em que a tarefa
 * abre: quem é o candidato e a pessoa que recorta pela unidade.
 *
 * <p>
 * WHY: fica fora de {@link RunOpenSteps}, que se lê a cada passo da execução
 * inteira, porque o resultado só interessa uma vez por tarefa, na abertura.
 */
public final class CandidateLookups {

  private final ExpressionEngine expressions;
  private final Scope scope;

  private CandidateLookups(ExpressionEngine expressions, Scope scope) {
    this.expressions = expressions;
    this.scope = scope;
  }

  /**
   * O que perguntar por candidato da etapa aberta, na ordem do desenho; vazio
   * na etapa que não os usa. Na instância de uma etapa que se repete, a
   * expressão enxerga também a raiz da repetição. {@code startedBy} é o id da
   * pessoa que iniciou a execução, e falta quando não foi uma pessoa.
   */
  public static List<CandidateLookup> of(RunLevel plan, RunState state,
      RunOpenStep step, String startedBy, ExpressionEngine expressions) {
    if (step.candidates() == null) {
      return List.of();
    }
    RunPlace place = RunPlace.locate(plan, step.step());
    Scope scope = RepetitionScope
        .within(
            RunExpressions.scopeOf(place.level(), place.scope(),
                state.data()),
            state.collections().get(step.step()), step.token())
        .withExecution(ExecutionScope.of(startedBy));
    CandidateLookups lookups = new CandidateLookups(expressions, scope);
    return step.candidates().all().stream().map(lookups::lookupOf).toList();
  }

  private CandidateLookup lookupOf(StepCandidate candidate) {
    Computed who = whoIs(candidate);
    if (who.problem() != null) {
      return failed(candidate, who.problem());
    }
    Computed unit = candidate.sameUnitAs() == null
        ? Computed.NOTHING
        : computed(candidate.sameUnitAs(), CandidateLookup::personProblem);
    if (unit.problem() != null) {
      return failed(candidate, unit.problem());
    }
    boolean over = who.values().size() > CandidateLookup.MAX_VALUES;
    return new CandidateLookup(candidate,
        who.values().stream().limit(CandidateLookup.MAX_VALUES).toList(),
        unit.values().isEmpty() ? null : unit.values().get(0),
        over ? CandidateLookup.Problem.OVER_LIMIT : null);
  }

  private static CandidateLookup failed(StepCandidate candidate,
      CandidateLookup.Problem problem) {
    return new CandidateLookup(candidate, List.of(), null, problem);
  }

  private Computed whoIs(StepCandidate candidate) {
    if (candidate.kind() == StepCandidate.Kind.CARD_ASSIGNEE) {
      return Computed.NOTHING;
    }
    return candidate.id() == null
        ? computed(candidate.expression(), CandidateLookup::valuesProblem)
        : Computed.of(List.of(candidate.id()));
  }

  private Computed computed(String expression,
      Function<Object, Optional<String>> problemOf) {
    if (!(expressions.evaluate(expression,
        scope) instanceof Evaluated(Object result))) {
      return Computed.failed(CandidateLookup.Problem.EXPRESSION_FAILED);
    }
    if (problemOf.apply(result).isPresent()) {
      return Computed.failed(CandidateLookup.Problem.INVALID_RESULT);
    }
    List<?> items = result instanceof List<?> list ? list : List.of(result);
    return Computed.of(items.stream().map(String.class::cast)
        .map(Names::trim).distinct().toList());
  }

  /** O que uma expressão deu: os textos dela ou o problema. */
  private record Computed(List<String> values,
      CandidateLookup.Problem problem) {

    private static final Computed NOTHING = of(List.of());

    static Computed of(List<String> values) {
      return new Computed(values, null);
    }

    static Computed failed(CandidateLookup.Problem problem) {
      return new Computed(List.of(), problem);
    }
  }
}
