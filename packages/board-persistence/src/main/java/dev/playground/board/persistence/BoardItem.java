package dev.playground.board.persistence;

import dev.playground.board.core.domain.model.Board;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardLabels;
import dev.playground.board.core.domain.model.BoardRule;
import dev.playground.board.core.domain.model.BoardRules;
import dev.playground.board.core.domain.model.CodePrefix;
import dev.playground.board.core.domain.model.ColumnId;
import dev.playground.board.core.domain.model.LegacyField;
import dev.playground.board.core.domain.model.LegacyFields;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondaryPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondarySortKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * NOTE: {@code nextNumber} e {@code cardCount} só mudam na gravação que cria
 * ou remove cartões. Por isso a configuração do quadro grava o item sem eles,
 * e a atualização que ignora atributos nulos os deixa como estão. O catálogo
 * de etiquetas vai em texto JSON ({@link LabelsJson}) e fica fora do item
 * quando está vazio, como o campo de transição {@code legacyBindings}, no
 * texto JSON em que chegou.
 */
@DynamoDbBean
public class BoardItem {

  private String pk;
  private String sk;
  private String gsi2pk;
  private String gsi2sk;
  private String boardId;
  private String workspaceId;
  private String name;
  private String codePrefix;
  private List<String> rules;
  private String doneColumnId;
  private String labels;
  private Long nextNumber;
  private Long cardCount;
  private Long revision;
  private String legacyBindings;

  static BoardItem of(Board board, Revision stored) {
    BoardItem item = configuration(board, stored);
    item.nextNumber = board.nextNumber();
    item.cardCount = board.cardCount();
    return item;
  }

  static BoardItem configuration(Board board, Revision stored) {
    BoardItem item = new BoardItem();
    item.pk = BoardTable.board(board.workspace(), board.id());
    item.sk = BoardTable.BOARD_SORT_KEY;
    item.gsi2pk = BoardTable.boards(board.workspace());
    item.gsi2sk = BoardTable.boardByName(board.nameKey(), board.id());
    item.boardId = board.id().value();
    item.workspaceId = board.workspace().value();
    item.name = board.name();
    item.codePrefix = board.codePrefix().value();
    item.rules = ruleNames(board.rules());
    item.doneColumnId = board.doneColumn().map(ColumnId::value).orElse(null);
    item.labels = board.labels().ordered().isEmpty()
        ? null
        : LabelsJson.write(board.labels());
    item.revision = stored.value();
    item.legacyBindings = board.legacy().value(LegacyField.BINDINGS)
        .orElse(null);
    return item;
  }

  static List<String> ruleNames(BoardRules rules) {
    return rules.enabled().stream().map(BoardRule::name).sorted().toList();
  }

  Board toBoard() {
    Set<BoardRule> enabled = EnumSet.noneOf(BoardRule.class);
    for (String rule : rules) {
      enabled.add(BoardRule.valueOf(rule));
    }
    return new Board(new BoardId(boardId), new WorkspaceId(workspaceId), name,
        new CodePrefix(codePrefix), new BoardRules(enabled),
        Optional.ofNullable(doneColumnId).map(ColumnId::new),
        labels == null ? BoardLabels.none() : LabelsJson.read(labels),
        nextNumber,
        cardCount, new Revision(revision), legacyOf(legacyBindings));
  }

  private static LegacyFields legacyOf(String bindings) {
    if (bindings == null) {
      return LegacyFields.none();
    }
    return new LegacyFields(Map.of(LegacyField.BINDINGS, bindings));
  }

  @DynamoDbPartitionKey
  public String getPk() {
    return pk;
  }

  public void setPk(String pk) {
    this.pk = pk;
  }

  @DynamoDbSortKey
  public String getSk() {
    return sk;
  }

  public void setSk(String sk) {
    this.sk = sk;
  }

  @DynamoDbSecondaryPartitionKey(indexNames = BoardTable.BY_NAME_INDEX)
  public String getGsi2pk() {
    return gsi2pk;
  }

  public void setGsi2pk(String gsi2pk) {
    this.gsi2pk = gsi2pk;
  }

  @DynamoDbSecondarySortKey(indexNames = BoardTable.BY_NAME_INDEX)
  public String getGsi2sk() {
    return gsi2sk;
  }

  public void setGsi2sk(String gsi2sk) {
    this.gsi2sk = gsi2sk;
  }

  public String getBoardId() {
    return boardId;
  }

  public void setBoardId(String boardId) {
    this.boardId = boardId;
  }

  public String getWorkspaceId() {
    return workspaceId;
  }

  public void setWorkspaceId(String workspaceId) {
    this.workspaceId = workspaceId;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getCodePrefix() {
    return codePrefix;
  }

  public void setCodePrefix(String codePrefix) {
    this.codePrefix = codePrefix;
  }

  public List<String> getRules() {
    return rules;
  }

  public void setRules(List<String> rules) {
    this.rules = rules;
  }

  public String getDoneColumnId() {
    return doneColumnId;
  }

  public void setDoneColumnId(String doneColumnId) {
    this.doneColumnId = doneColumnId;
  }

  public Long getNextNumber() {
    return nextNumber;
  }

  public void setNextNumber(Long nextNumber) {
    this.nextNumber = nextNumber;
  }

  public Long getCardCount() {
    return cardCount;
  }

  public void setCardCount(Long cardCount) {
    this.cardCount = cardCount;
  }

  public String getLabels() {
    return labels;
  }

  public void setLabels(String labels) {
    this.labels = labels;
  }

  public Long getRevision() {
    return revision;
  }

  public void setRevision(Long revision) {
    this.revision = revision;
  }

  public String getLegacyBindings() {
    return legacyBindings;
  }

  public void setLegacyBindings(String legacyBindings) {
    this.legacyBindings = legacyBindings;
  }
}
