package dev.processplatform.process.core.domain.model;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.ExecutionScope;
import dev.processplatform.process.graph.domain.model.InstanceScope;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.model.RepeatedSteps;
import dev.processplatform.process.graph.domain.model.RepetitionScope;
import dev.processplatform.process.graph.domain.model.StepRepetition;

/**
 * O que uma expressão de um lugar do canvas consegue ler: os nós do nível que
 * oferecem dados, as entradas declaradas pelo subprocesso dono, quando a ordem
 * importa, os nós por onde o fluxo pode ter passado antes, no bloco que
 * repete, os dados da repetição, e, no candidato da tarefa, os da execução.
 *
 * <p>
 * NOTE: {@code inputs} é {@code null} no canvas principal, que não declara as
 * que a chamada manda; {@code upstream} é {@code null} quando a ordem não
 * importa (as saídas do subprocesso leem qualquer nó de dentro);
 * {@code repetition} é {@code null} fora do bloco que repete, e
 * {@code execution}, fora do candidato da tarefa.
 */
record DataContext(List<OfferedStep> steps, Set<String> inputs,
    Set<String> upstream, Set<String> repetition, Set<String> execution,
    ChoiceOptions choices) {

  /** O contexto de quem só lê as etapas e as entradas. */
  DataContext(List<OfferedStep> steps, Set<String> inputs,
      Set<String> upstream) {
    this(steps, inputs, upstream, null, null);
  }

  DataContext(List<OfferedStep> steps, Set<String> inputs,
      Set<String> upstream, Set<String> repetition, Set<String> execution) {
    this(steps, inputs, upstream, repetition, execution, ChoiceOptions.none());
  }

  DataContext withChoices(ChoiceOptions compared) {
    return new DataContext(steps, inputs, upstream, repetition, execution,
        compared);
  }

  /** O que os campos do bloco leem: o que repete soma a repetição. */
  DataContext forFieldsOf(Node node) {
    if (RepeatedSteps.isRepeated(node)) {
      return new DataContext(steps, inputs, upstream, instanceData(node), null,
          choices);
    }
    return node.kind() == NodeKind.FOR_EACH
        ? new DataContext(steps, inputs, upstream, RepetitionScope.ATTRIBUTES,
            null, choices)
        : this;
  }

  /**
   * O que a expressão de um candidato da tarefa lê: o que os campos dela leem
   * e a execução.
   */
  DataContext forCandidatesOf(Node node) {
    return new DataContext(steps, inputs, upstream,
        forFieldsOf(node).repetition(), ExecutionScope.ATTRIBUTES, choices);
  }

  /**
   * O que a condição de conclusão da etapa que se repete lê: a repetição e,
   * só nela, as respostas já dadas à própria etapa.
   */
  DataContext forCompletionOf(Node node) {
    Set<String> answered = new HashSet<>(upstream);
    answered.add(node.id());
    return new DataContext(steps, inputs, answered, instanceData(node), null,
        choices);
  }

  /** A origem desconhecida já é um problema do bloco; aqui, vale a lista. */
  private static Set<String> instanceData(Node node) {
    return InstanceScope.attributesOf(StepRepetition.Origin
        .fromValue(node.data().repetition().source().kind())
        .orElse(StepRepetition.Origin.LIST));
  }

  Optional<OfferedStep> step(String key) {
    for (OfferedStep step : steps) {
      if (step.key().equals(key)) {
        return Optional.of(step);
      }
    }
    return Optional.empty();
  }
}
