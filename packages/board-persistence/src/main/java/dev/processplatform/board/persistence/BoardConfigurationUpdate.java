package dev.processplatform.board.persistence;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.Revision;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Update;

/**
 * A atualização que grava a configuração do quadro sobre a revisão lida: nome,
 * prefixo, regras, a ordenação no índice, a revisão nova, a coluna de
 * conclusão e o catálogo de etiquetas, estes dois apagados com {@code REMOVE}
 * quando o quadro fica sem eles.
 *
 * <p>
 * WHY: a expressão é montada aqui, e não pelo cliente enhanced, porque ele só
 * apaga atributo ao gravar o item inteiro, o que apagaria também
 * {@code nextNumber} e {@code cardCount}, que só mudam com os cartões.
 */
final class BoardConfigurationUpdate {

  private static final String DONE_COLUMN = "doneColumnId";
  private static final String LABELS = "labels";

  private final Map<String, String> names = new HashMap<>();
  private final Map<String, AttributeValue> values = new HashMap<>();
  private final List<String> assignments = new ArrayList<>();
  private final List<String> removals = new ArrayList<>();

  private BoardConfigurationUpdate() {
  }

  static Update of(String table, Board read, Board changed, Revision stored) {
    BoardConfigurationUpdate update = new BoardConfigurationUpdate();
    update.set("name", AttributeValue.fromS(changed.name()));
    update.set("codePrefix",
        AttributeValue.fromS(changed.codePrefix().value()));
    update.set("rules", rules(changed));
    update.set("gsi2sk", AttributeValue
        .fromS(BoardTable.boardByName(changed.nameKey(), changed.id())));
    update.set("revision",
        AttributeValue.fromN(Long.toString(stored.value())));
    if (changed.doneColumn().isPresent()) {
      update.set(DONE_COLUMN,
          AttributeValue.fromS(changed.doneColumn().get().value()));
    } else {
      update.remove(DONE_COLUMN);
    }
    if (changed.labels().ordered().isEmpty()) {
      update.remove(LABELS);
    } else {
      update.set(LABELS,
          AttributeValue.fromS(LabelsJson.write(changed.labels())));
    }
    update.values.put(":expected",
        AttributeValue.fromN(Long.toString(read.revision().value())));
    return Update.builder().tableName(table)
        .key(Map.of("pk",
            AttributeValue
                .fromS(BoardTable.board(read.workspace(), read.id())),
            "sk", AttributeValue.fromS(BoardTable.BOARD_SORT_KEY)))
        .updateExpression(update.expression())
        .conditionExpression("#revision = :expected")
        .expressionAttributeNames(update.names)
        .expressionAttributeValues(update.values).build();
  }

  private String expression() {
    String expression = "SET " + String.join(", ", assignments);
    if (removals.isEmpty()) {
      return expression;
    }
    return expression + " REMOVE " + String.join(", ", removals);
  }

  private void remove(String attribute) {
    names.put("#" + attribute, attribute);
    removals.add("#" + attribute);
  }

  private void set(String attribute, AttributeValue value) {
    names.put("#" + attribute, attribute);
    values.put(":" + attribute, value);
    assignments.add("#" + attribute + " = :" + attribute);
  }

  private static AttributeValue rules(Board board) {
    List<AttributeValue> enabled = new ArrayList<>();
    for (String rule : BoardItem.ruleNames(board.rules())) {
      enabled.add(AttributeValue.fromS(rule));
    }
    return AttributeValue.fromL(enabled);
  }
}
