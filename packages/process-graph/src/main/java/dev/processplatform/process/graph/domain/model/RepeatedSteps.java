package dev.processplatform.process.graph.domain.model;

/**
 * A tarefa humana e a aprovação que se repetem, no desenho: a etapa tem uma
 * saída só e entrega cada dado como lista, com uma posição por instância.
 */
public final class RepeatedSteps {

  private RepeatedSteps() {
  }

  /** O desenho pede que a etapa se repita, mesmo com o valor fora da regra. */
  public static boolean isRepeated(Node node) {
    return NodeTypes.of(node.kind()).uses(NodeField.REPETITION)
        && node.data().has(NodeField.REPETITION);
  }

  /**
   * O nó como a semântica o lê: a que ainda não repete etapas abre a etapa
   * uma vez, com as saídas de sempre.
   */
  static Node readBy(Semantics semantics, Node node) {
    return isRepeated(node) && !semantics.repeatsAttendedSteps()
        ? node.withData(node.data().without(NodeField.REPETITION))
        : node;
  }
}
