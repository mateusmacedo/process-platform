package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.port.out.ActivityTypes;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine.Scope;

/**
 * A tarefa automatizada e o envio de mensagem, os blocos que guardam uma
 * atividade do catálogo, a conexão e a expressão de cada campo da entrada
 * (ADR 0044), e os campos do resultado de quem executa a atividade.
 */
public final class ActivityBlocks {

  private static final Set<NodeKind> KINDS = Set.of(NodeKind.AUTOMATED_TASK,
      NodeKind.SEND_MESSAGE);

  private ActivityBlocks() {
  }

  /** O tipo guarda a atividade, a conexão e a entrada. */
  public static boolean isActivityBlock(Node node) {
    return KINDS.contains(node.kind());
  }

  /**
   * O bloco executa a atividade do catálogo na semântica dada: a mesma regra
   * do desvio do workflow para o worker de atividades. O envio cuja mensagem a
   * plataforma publica fica de fora.
   */
  public static boolean runsActivity(Node node, Semantics semantics) {
    return semantics.runsCatalogActivities() && isActivityBlock(node)
        && written(node) != null && !MessageTasks.publishes(node, semantics);
  }

  /** A atividade escrita no bloco, ou vazio sem ela ou fora da forma. */
  public static Optional<ActivityRef> activityOf(Node node) {
    return ActivityRef.parse(written(node));
  }

  /**
   * Os campos do resultado do bloco que executa a atividade: as propriedades
   * da saída dela, com o nome como chave (nenhuma, quando o catálogo não a
   * tem); vazio quando o bloco não executa atividade nessa semântica, e o
   * resultado é o dos campos a preencher desenhados. Na atividade guiada, são
   * os simples da mensagem de saída da operação ({@link ActivityInForce}).
   */
  public static Optional<List<StepField>> activityResult(Node node,
      Semantics semantics, Declarations declarations,
      ActivityTypes activities) {
    if (!runsActivity(node, semantics)) {
      return Optional.empty();
    }
    List<StepField> fields = ActivityInForce.of(node, declarations, activities)
        .map(ActivityType::resultFields).orElse(List.of());
    return Optional.of(fields);
  }

  /**
   * A saída inteira da atividade que o bloco executa, com os objetos e as
   * listas; vazio quando ele não executa atividade nessa semântica.
   */
  static Optional<List<ItemField>> activityOutput(Node node,
      Semantics semantics, Declarations declarations,
      ActivityTypes activities) {
    if (!runsActivity(node, semantics)) {
      return Optional.empty();
    }
    List<ItemField> output = ActivityInForce.of(node, declarations, activities)
        .map(ActivityType::output).orElse(List.of());
    return Optional.of(output);
  }

  /**
   * A entrada da atividade da etapa no endereço dado, calculada pelas
   * expressões do bloco com os dados que a etapa enxerga (as etapas do nível
   * dela e as entradas do subprocesso dono do nível), como os valores
   * iniciais dos campos de uma etapa aberta: cada campo com expressão entra
   * pela chave, exata, e o que não se calcula vira um problema com o nome do
   * campo. O objeto e a lista da operação entram ajustados à estrutura, e o que
   * não serve dentro deles também é um problema. A expressão em branco não
   * entra; o endereço que não leva a um bloco de atividade dá a entrada vazia.
   */
  public static ActivityInput inputOf(RunLevel plan, RunState state,
      String ref, ExpressionEngine expressions) {
    RunPlace place = RunPlace.locate(plan, ref);
    if (place == null || !isActivityBlock(place.step().node())) {
      return ActivityInput.EMPTY;
    }
    Scope scope = RunExpressions.scopeOf(place.level(), place.scope(),
        state.data());
    Map<String, Object> values = new LinkedHashMap<>();
    List<String> problems = new ArrayList<>();
    for (DataMapping mapping : place.step().node().data().inputMappings()) {
      if (mapping.expression().isBlank()) {
        continue;
      }
      Object value = mapped(place.step(), mapping, expressions, scope,
          problems);
      if (value != null) {
        values.put(mapping.key(), value);
      }
    }
    return new ActivityInput(values, problems);
  }

  /** O valor da entrada; nulo, com o problema anotado, se não se calcula. */
  private static Object mapped(RunStep step, DataMapping mapping,
      ExpressionEngine expressions, Scope scope, List<String> problems) {
    Optional<ItemField> structured = structuredInput(step, mapping.key());
    RunExpressions.Computed result = structured
        .map(field -> RunExpressions.ofField(expressions, field,
            mapping.expression(), scope))
        .orElseGet(() -> RunExpressions.value(expressions,
            mapping.expression(), scope));
    if (!result.ok()) {
      problems.add(mapping.key() + ": " + result.problem());
      return null;
    }
    return structured.isEmpty()
        ? result.value()
        : fitted(structured.get(), result.value(), problems);
  }

  /** O valor ajustado à estrutura; o que não serve nela vai aos problemas. */
  private static Object fitted(ItemField field, Object value,
      List<String> problems) {
    PayloadValues.Fitted fitted = PayloadValues.fitted(field, value);
    problems.addAll(PayloadValues.problemsOf(fitted.misfits()));
    return fitted.value();
  }

  /** O campo da operação da etapa que recebe um objeto ou uma lista. */
  private static Optional<ItemField> structuredInput(RunStep step,
      String name) {
    return step.call() == null
        ? Optional.empty()
        : step.call().input().stream()
            .filter(field -> !(field instanceof ActivityField))
            .filter(field -> field.name().equals(name)).findFirst();
  }

  private static String written(Node node) {
    String text = node.data().text(NodeField.ACTIVITY_TYPE);
    return text == null || text.isBlank() ? null : text;
  }
}
