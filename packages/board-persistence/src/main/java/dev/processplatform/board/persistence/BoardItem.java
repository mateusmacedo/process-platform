package dev.processplatform.board.persistence;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.board.core.domain.model.Board;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardLabels;
import dev.processplatform.board.core.domain.model.BoardRule;
import dev.processplatform.board.core.domain.model.BoardRules;
import dev.processplatform.board.core.domain.model.CodePrefix;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.WorkspaceId;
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
 * quando está vazio.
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
    return item;
  }

  /**
   * WHY: quadros gravados antes da retirada das reações fixas trazem nomes que
   * não existem mais; a leitura os ignora, porque não há migrador (ADR 0047).
   */
  private static Optional<BoardRule> readRule(String name) {
    return Arrays.stream(BoardRule.values())
        .filter(rule -> rule.name().equals(name)).findFirst();
  }

  static List<String> ruleNames(BoardRules rules) {
    return rules.enabled().stream().map(BoardRule::name).sorted().toList();
  }

  Board toBoard() {
    Set<BoardRule> enabled = EnumSet.noneOf(BoardRule.class);
    for (String rule : rules) {
      readRule(rule).ifPresent(enabled::add);
    }
    return new Board(new BoardId(boardId), new WorkspaceId(workspaceId), name,
        new CodePrefix(codePrefix), new BoardRules(enabled),
        Optional.ofNullable(doneColumnId).map(ColumnId::new),
        labels == null ? BoardLabels.none() : LabelsJson.read(labels),
        nextNumber, cardCount, new Revision(revision));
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
}
