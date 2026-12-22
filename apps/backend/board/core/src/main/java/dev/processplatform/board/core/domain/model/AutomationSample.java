package dev.processplatform.board.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Um evento de exemplo para o teste a seco da automação. Não é gravado: só
 * alimenta a condição e mostra o que a automação faria.
 *
 * <p>
 * NOTE: a entrada da condição sai da {@link AutomationEntry}, a mesma que a
 * execução usa; aqui só se monta o evento e o cartão de exemplo.
 */
public record AutomationSample(String type, int version, Card card,
    Optional<String> cause, Optional<Instant> scheduledAt) {

  /**
   * {@code siblingsTotal} e {@code siblingsConcluded} são os filhos do pai, com
   * o próprio cartão; zero quando o cartão não tem pai. {@code title} vai vazio
   * quando o corpo do teste não o traz.
   */
  public record Card(String id, String column, String assignee, String parent,
      String due, List<String> labels, Map<String, String> fields,
      int siblingsTotal, int siblingsConcluded, String title) {

    public Card(String id, String column, String assignee, String parent,
        String due, List<String> labels, Map<String, String> fields,
        int siblingsTotal, int siblingsConcluded) {
      this(id, column, assignee, parent, due, labels, fields, siblingsTotal,
          siblingsConcluded, "");
    }

    public Card(String id, String column, String assignee, String parent,
        String due, List<String> labels, Map<String, String> fields) {
      this(id, column, assignee, parent, due, labels, fields, 0, 0);
    }

    public Card {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(column, "column");
      Objects.requireNonNull(assignee, "assignee");
      Objects.requireNonNull(parent, "parent");
      Objects.requireNonNull(due, "due");
      Objects.requireNonNull(title, "title");
      labels = List.copyOf(labels);
      fields = Map.copyOf(fields);
    }

    AutomationEntry.EntryCard entry() {
      return new AutomationEntry.EntryCard(id, title, column, assignee, due,
          labels, fields, parent, siblingsTotal, siblingsConcluded);
    }
  }

  public AutomationSample(String type, int version, Card card,
      Optional<String> cause) {
    this(type, version, card, cause, Optional.empty());
  }

  public AutomationSample(String type, int version, Card card) {
    this(type, version, card, Optional.empty(), Optional.empty());
  }

  public AutomationSample {
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(card, "card");
    Objects.requireNonNull(cause, "cause");
    Objects.requireNonNull(scheduledAt, "scheduledAt");
  }

  public ExpressionEngine.Scope scope() {
    return new AutomationEntry(
        new AutomationEntry.EntryEvent(type, version, scheduledAt, cause),
        card.entry()).scope();
  }
}
