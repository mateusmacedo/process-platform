package dev.processplatform.process.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.DataMapping;
import dev.processplatform.process.graph.domain.model.ItemDeclaration;
import dev.processplatform.process.graph.domain.model.Node;
import dev.processplatform.process.graph.domain.model.NodeField;

/**
 * A correspondência entre as expressões escritas para uma carga e os campos da
 * estrutura dela: campo que não existe, repetido ou obrigatório sem expressão.
 */
final class PayloadRules {

  private PayloadRules() {
  }

  /**
   * {@code owner} abre o id do problema do campo que falta, e {@code ofNoun}
   * diz de quem é a carga, como em "da mensagem".
   */
  static List<ValidationIssue> of(Node node, NodeField field,
      ItemDeclaration item, List<DataMapping> mappings, String owner,
      String ofNoun) {
    Set<String> names = new HashSet<>();
    for (ActivityField property : item.properties()) {
      names.add(property.name());
    }
    List<ValidationIssue> issues = new ArrayList<>();
    Set<String> mapped = new HashSet<>();
    for (DataMapping mapping : mappings) {
      if (!names.contains(mapping.key())) {
        issues.add(EventRules.issue("unknown-payload-property", node,
            mapping.id(), "o campo \"" + mapping.key()
                + "\" não existe na estrutura " + ofNoun,
            field));
      } else if (!mapped.add(mapping.key())) {
        issues.add(EventRules.issue("repeated-payload-property", node,
            mapping.id(),
            "o campo \"" + mapping.key() + "\" é preenchido mais de uma vez",
            field));
      }
    }
    for (ActivityField property : item.properties()) {
      if (property.required() && !mapped.contains(property.name())) {
        issues.add(EventRules.issue("missing-payload-property", node,
            owner + property.name(), "falta preencher o campo obrigatório \""
                + property.name() + "\" " + ofNoun,
            field));
      }
    }
    return issues;
  }
}
