package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.process.graph.domain.model.DataObjects;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;

/**
 * O item de dados que o objeto do desenho representa precisa existir entre as
 * definições do processo; o objeto sem item, ou sem nenhuma ligação, publica.
 */
final class DataObjectRules {

  static final String CODE = "unknown-data-item";

  private DataObjectRules() {
  }

  static List<ValidationIssue> of(Graph level) {
    List<ValidationIssue> issues = new ArrayList<>();
    for (Node node : level.nodes()) {
      if (DataObjects.isObject(node) && refersToNothing(level, node)) {
        issues.add(ValidationIssue
            .ofNode(CODE, node.id(), node.name()
                + ": o item de dados escolhido não existe mais.")
            .about(NodeField.ITEM_REF));
      }
    }
    return issues;
  }

  private static boolean refersToNothing(Graph level, Node node) {
    String itemRef = node.data().text(NodeField.ITEM_REF);
    return itemRef != null && level.declarations().item(itemRef).isEmpty();
  }
}
