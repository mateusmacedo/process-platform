package dev.playground.board.adapters.out.persistence;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.Revision;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Update;

/**
 * A atualização que grava a configuração do quadro sobre a revisão lida: nome,
 * prefixo, regras, a ordenação no índice, a revisão nova e a coluna de
 * conclusão, apagada com {@code REMOVE} quando o quadro fica sem ela.
 *
 * <p>
 * WHY: a expressão é montada aqui, e não pelo cliente enhanced, porque ele só
 * apaga atributo ao gravar o item inteiro, o que apagaria também
 * {@code nextNumber} e {@code cardCount}, que só mudam com os cartões.
 */
final class BoardConfigurationUpdate {

  private static final String DONE_COLUMN = "doneColumnId";

  private final Map<String, String> names = new HashMap<>();
  private final Map<String, AttributeValue> values = new HashMap<>();
  private final List<String> assignments = new ArrayList<>();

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
    String removal = "";
    if (changed.doneColumn().isPresent()) {
      update.set(DONE_COLUMN,
          AttributeValue.fromS(changed.doneColumn().get().value()));
    } else {
      update.names.put("#" + DONE_COLUMN, DONE_COLUMN);
      removal = " REMOVE #" + DONE_COLUMN;
    }
    update.values.put(":expected",
        AttributeValue.fromN(Long.toString(read.revision().value())));
    return Update.builder().tableName(table)
        .key(Map.of("pk",
            AttributeValue
                .fromS(BoardTable.board(read.workspace(), read.id())),
            "sk", AttributeValue.fromS(BoardTable.BOARD)))
        .updateExpression(
            "SET " + String.join(", ", update.assignments) + removal)
        .conditionExpression("#revision = :expected")
        .expressionAttributeNames(update.names)
        .expressionAttributeValues(update.values).build();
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
