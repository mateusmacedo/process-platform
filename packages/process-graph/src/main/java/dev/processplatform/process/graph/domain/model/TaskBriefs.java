package dev.processplatform.process.graph.domain.model;

import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * O que a etapa aberta leva à pessoa além do formulário, calculado no estado
 * em que a tarefa abre.
 *
 * <p>
 * WHY: fica fora de {@link RunOpenSteps}, que se lê a cada passo da execução
 * inteira, porque o retrato só interessa uma vez por tarefa, na abertura.
 */
public final class TaskBriefs {

  private static final Set<NodeKind> BRIEFED_KINDS = Set
      .of(NodeKind.HUMAN_TASK, NodeKind.APPROVAL);

  private static final String NO_TOKEN = "";

  private TaskBriefs() {
  }

  /**
   * O que a etapa do endereço leva, com os dados que uma expressão dela
   * enxerga; vazio no bloco que não é tarefa humana nem aprovação e na versão
   * de semântica anterior.
   */
  public static Optional<TaskBrief> of(RunLevel plan, RunState state,
      String ref, ExpressionEngine expressions) {
    return of(plan, state, new RunToken(NO_TOKEN, ref, RunToken.State.PENDING),
        expressions);
  }

  /**
   * O mesmo, para a ficha: na instância de uma etapa que se repete, o assunto
   * e a prioridade enxergam também a raiz da repetição.
   */
  public static Optional<TaskBrief> of(RunLevel plan, RunState state,
      RunToken token, ExpressionEngine expressions) {
    String ref = token.ref();
    RunPlace place = RunPlace.locate(plan, ref);
    if (place == null || !plan.semantics().briefsHumanTasks()
        || !BRIEFED_KINDS.contains(place.step().kind())) {
      return Optional.empty();
    }
    Scope scope = RepetitionScope.within(
        RunExpressions.scopeOf(place.level(), place.scope(), state.data()),
        state.collections().get(ref), token.id());
    return Optional.of(new TaskBrief(
        RunTaskPresentation.of(place.step(), expressions, scope),
        RunTaskData.of(place, state, scope)));
  }
}
