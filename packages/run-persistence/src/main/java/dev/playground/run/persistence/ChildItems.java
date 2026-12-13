package dev.playground.run.persistence;

import dev.playground.run.core.domain.model.ProcessRun;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.model.WorkspaceId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.Put;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * NOTE: a execução filha também fica na partição da mãe (ADR 0043), num item
 * {@code CHILD#<iniciadaEm>#<filha>} com a imagem inteira dela, regravado na
 * mesma transação de cada gravação da filha, para a página das filhas sair
 * de uma leitura da própria tabela, com leitura forte, sem índice novo. A
 * imagem não leva as chaves dos índices, para a filha não aparecer duas
 * vezes nas listas.
 */
final class ChildItems {

  static final String PREFIX = "CHILD#";
  private static final List<String> INDEX_KEYS = List.of("gsi1pk", "gsi1sk",
      "gsi2pk", "gsi2sk");

  private ChildItems() {
  }

  /** A gravação do item da filha na partição da mãe; nada na que não é. */
  static List<TransactWriteItem> writes(String table, WorkspaceId workspace,
      ProcessRun run, Map<String, AttributeValue> image) {
    if (run.parent().isEmpty()) {
      return List.of();
    }
    RunId mother = run.parent().get().run();
    Map<String, AttributeValue> item = new HashMap<>(image);
    INDEX_KEYS.forEach(item::remove);
    item.putAll(RunTable.keyOf(RunTable.run(workspace, mother),
        sortKey(run)));
    return List.of(TransactWriteItem.builder()
        .put(Put.builder().tableName(table).item(item).build()).build());
  }

  /** As filhas ordenam pelo início e, no mesmo instante, pelo id. */
  static String sortKey(ProcessRun run) {
    return PREFIX + RunTable.sortable(run.startedAt()) + RunTable.SEPARATOR
        + run.id().value();
  }
}
