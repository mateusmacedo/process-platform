package dev.processplatform.board.core.domain.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * A entrada da condição CEL de uma automação: {@code entrada.evento} e
 * {@code entrada.cartao}. A execução e o teste a seco montam essa entrada aqui,
 * para que o mesmo cartão e o mesmo evento deem o mesmo escopo nos dois.
 *
 * <p>
 * Toda chave existe em toda entrada. Quando o dado não se aplica, a chave vai
 * com o neutro do tipo: texto vazio para {@code instante}, {@code causa},
 * {@code id}, {@code titulo}, {@code coluna}, {@code responsavel},
 * {@code prazo}
 * e {@code pai}; zero para {@code irmaos.total} e {@code irmaos.concluidos};
 * lista vazia para {@code etiquetas}; mapa vazio para {@code campos}. Assim a
 * condição não falha por campo ausente.
 *
 * <p>
 * NOTE: {@code campos} vai como texto: texto como está, número sem zeros à
 * direita e sim ou não como {@code "true"} ou {@code "false"}. O corpo do teste
 * a seco também é texto, e o número tem de ser o mesmo nos dois caminhos.
 */
public record AutomationEntry(EntryEvent event, EntryCard card) {

  public AutomationEntry {
    Objects.requireNonNull(event, "event");
    Objects.requireNonNull(card, "card");
  }

  public ExpressionEngine.Scope scope() {
    Map<String, Object> eventData = new HashMap<>();
    eventData.put("tipo", event.type());
    eventData.put("versao", (double) event.version());
    eventData.put("instante", event.scheduledAt().map(Instant::toString)
        .orElse(""));
    eventData.put("causa", event.cause().orElse(""));
    Map<String, Object> cardData = new HashMap<>();
    cardData.put("id", card.id());
    cardData.put("titulo", card.title());
    cardData.put("coluna", card.column());
    cardData.put("responsavel", card.assignee());
    cardData.put("prazo", card.due());
    cardData.put("etiquetas", card.labels());
    cardData.put("campos", card.fields());
    cardData.put("pai", card.parent());
    cardData.put("irmaos", Map.of("total", (double) card.siblingsTotal(),
        "concluidos", (double) card.siblingsConcluded()));
    return new ExpressionEngine.Scope(Map.of(),
        Map.of("evento", eventData, "cartao", cardData));
  }

  /**
   * O evento que a condição enxerga. O instante só existe na agenda, e a causa
   * só no {@code run.closed}; fora disso, as duas chaves vão vazias.
   *
   * <p>
   * WHY: o instante vai como texto ISO-8601, que a condição compara sem depender
   * do tipo de data do motor.
   */
  public record EntryEvent(String type, int version,
      Optional<Instant> scheduledAt, Optional<String> cause) {

    public EntryEvent {
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(scheduledAt, "scheduledAt");
      Objects.requireNonNull(cause, "cause");
    }
  }

  /**
   * O cartão que a condição enxerga, já em valores simples. {@code parent} é o
   * id do pai, ou vazio; {@code siblingsTotal} conta o próprio cartão e não
   * conta os arquivados, e é zero sem pai; {@code siblingsConcluded} conta os
   * irmãos na coluna de conclusão do quadro.
   */
  public record EntryCard(String id, String title, String column,
      String assignee, String due, List<String> labels,
      Map<String, String> fields, String parent, int siblingsTotal,
      int siblingsConcluded) {

    /** O cartão quando o evento não tem cartão: todas as chaves, com neutros. */
    public static final EntryCard NONE = new EntryCard("", "", "", "", "",
        List.of(), Map.of(), "", 0, 0);

    public EntryCard {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(title, "title");
      Objects.requireNonNull(column, "column");
      Objects.requireNonNull(assignee, "assignee");
      Objects.requireNonNull(due, "due");
      Objects.requireNonNull(parent, "parent");
      labels = List.copyOf(labels);
      fields = Map.copyOf(fields);
    }

    /** O cartão carregado do quadro, com o pai e as contagens dos irmãos. */
    public static EntryCard of(Card card, String parent, int siblingsTotal,
        int siblingsConcluded) {
      return new EntryCard(card.id().value(), card.title(),
          card.column().value(),
          card.assignee().map(PersonId::value).orElse(""),
          card.due().map(due -> due.date().toString()).orElse(""),
          card.labels().stream().map(LabelId::value).toList(),
          textOf(card.fields()), parent, siblingsTotal, siblingsConcluded);
    }

    private static Map<String, String> textOf(CardFieldValues fields) {
      return fields.values().entrySet().stream().collect(Collectors.toMap(
          Map.Entry::getKey, entry -> text(entry.getValue())));
    }

    private static String text(Object value) {
      if (value instanceof BigDecimal decimal) {
        return decimal.toPlainString();
      }
      return String.valueOf(value);
    }
  }
}
