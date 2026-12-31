package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.model.DataKeys;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.GraphPaths;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.OfferedStep;
import dev.processplatform.process.graph.domain.model.RepeatedSteps;
import dev.processplatform.process.graph.domain.model.StepField;

/**
 * Um dado que o desenho tem: a chave, o tipo do campo que o preenche e as
 * opções, quando a escolha é fechada.
 *
 * <p>
 * NOTE: o desenho vem do {@link SharedDesign} ou da própria proposta, em que
 * cada campo já traz a chave dele.
 */
record OfferedData(String key, String type, List<String> options) {

  private static final List<String> STEP_KEYS = DataKeys.STEP_DATA;

  static OfferedData of(StepField field) {
    List<String> options = field.options() == null
        ? List.of()
        : field.options();
    return new OfferedData(field.key(), field.type(), options);
  }

  /**
   * O dado que {@code readerId} pode ler de {@code nodeId}: só o de um bloco
   * que o fluxo pode ter passado antes de chegar nele, e que não se repete.
   *
   * <p>
   * WHY: a etapa que se repete deixa uma lista em cada dado, com um valor por
   * instância, e a comparação da proposta é com um valor só.
   */
  static OfferedData readBy(Graph design, String readerId, String nodeId,
      String key) {
    Node node = design.node(nodeId).orElse(null);
    if (node == null || RepeatedSteps.isRepeated(node)
        || !GraphPaths.upstream(design, readerId).contains(nodeId)
        || !isLeftBy(design, nodeId, key)) {
      throw new RefusedProposal(SuggestionFailure.UNKNOWN_DATA);
    }
    return typed(node, key);
  }

  /** A chave com que as expressões nomeiam o bloco. */
  static String stepKeyOf(Graph design, String nodeId) {
    for (OfferedStep step : OfferedStep.of(design)) {
      if (step.nodeId().equals(nodeId)) {
        return step.key();
      }
    }
    throw new RefusedProposal(SuggestionFailure.UNKNOWN_DATA);
  }

  private static boolean isLeftBy(Graph design, String nodeId, String key) {
    for (OfferedStep step : OfferedStep.of(design)) {
      if (step.nodeId().equals(nodeId)) {
        return step.offers(key);
      }
    }
    return false;
  }

  /** O dado de um campo que vem antes de {@code fieldId} no formulário. */
  static OfferedData before(Node node, String fieldId, String key) {
    for (StepField field : node.data().fields()) {
      if (field.id().equals(fieldId)) {
        break;
      }
      if (field.key().equals(key)) {
        return of(field);
      }
    }
    throw new RefusedProposal(SuggestionFailure.UNKNOWN_DATA);
  }

  /** As chaves que o bloco deixa além das do formulário dele. */
  static List<String> beyondTheForm(Graph design, String nodeId) {
    List<String> keys = new ArrayList<>();
    for (OfferedStep step : OfferedStep.of(design)) {
      if (step.nodeId().equals(nodeId)) {
        keys.addAll(step.data());
      }
    }
    design.node(nodeId).ifPresent(node -> node.data().fields()
        .forEach(field -> keys.remove(field.key())));
    return keys;
  }

  private static OfferedData typed(Node node, String key) {
    for (StepField field : node.data().fields()) {
      if (key.equals(field.key())) {
        return of(field);
      }
    }
    String type = STEP_KEYS.contains(key)
        ? StepBlocks.TEXT
        : StepBlocks.COMPUTED;
    return new OfferedData(key, type, List.of());
  }
}
