package dev.processplatform.board.persistence;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Archival;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Card;
import dev.processplatform.board.core.domain.model.CardDue;
import dev.processplatform.board.core.domain.model.CardFieldValues;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.Checklist;
import dev.processplatform.board.core.domain.model.ChildCounts;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.LabelId;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.Position;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.model.StepDelegation;
import dev.processplatform.board.core.domain.model.TaskId;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondaryPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondarySortKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * NOTE: o cartão tem a partição dele e entra no índice {@code gsi1} pela
 * coluna, em ordem de posição. A descrição vazia, o tipo, os valores dos
 * campos, as etiquetas, o prazo, o checklist, o responsável e o pai ausentes
 * ficam fora do item, e {@code dueDone} só aparece com o prazo cumprido; os
 * valores dos campos e o checklist vão em texto JSON ({@link FieldsJson} e
 * {@link ChecklistJson}). {@code attachments} conta os anexos, que ficam em
 * itens próprios ({@link AttachmentItem}), e fica fora do item quando é zero.
 * {@code blockedBy} lista os ids dos bloqueadores, {@code relatedTo}, os dos
 * cartões relacionados, e {@code children} conta os filhos diretos por id de
 * coluna; os três ficam fora quando vazios. O
 * cartão arquivado guarda {@code archivedAt} e {@code archivedWith} (o cartão
 * arquivado que o levou) e sai do índice da coluna: a raiz entra no arquivo
 * do quadro, no mesmo índice, e os descendentes ficam fora dele. A execução
 * reservada vai
 * em {@code runId} e, no texto JSON, em {@code runReservation}
 * ({@link RunJson});
 * os dois ficam fora do item quando o cartão não tem execução. A etapa
 * delegada que o cartão filho executa vai em {@code delegatedTaskId},
 * {@code delegatedOwnerId} e {@code delegatedRunId}, fora do item sem ela;
 * {@code delegationEnded} marca o elo que a execução encerrou. A
 * espera por vaga na coluna de um marco vai em {@code capacityWait}, no texto
 * JSON ({@link WaitJson}), fora do item sem ela.
 */
@DynamoDbBean
public class CardItem {

  private String pk;
  private String sk;
  private String gsi1pk;
  private String gsi1sk;
  private String cardId;
  private String boardId;
  private String columnId;
  private Long number;
  private String position;
  private String title;
  private String description;
  private String typeId;
  private String fields;
  private List<String> labelIds;
  private String due;
  private Boolean dueDone;
  private String checklist;
  private String assigneeId;
  private String parentId;
  private List<String> blockedBy;
  private List<String> relatedTo;
  private Map<String, Integer> children;
  private Integer attachments;
  private String archivedAt;
  private String archivedWith;
  private Long revision;
  private String runId;
  private String runReservation;
  private String delegatedTaskId;
  private String delegatedOwnerId;
  private String delegatedRunId;
  private Boolean delegationEnded;
  private String capacityWait;

  static CardItem of(WorkspaceId workspace, Card card, Revision stored) {
    CardItem item = new CardItem();
    item.pk = BoardTable.card(workspace, card.id());
    item.sk = BoardTable.CARD_SORT_KEY;
    item.placeInIndex(workspace, card);
    item.cardId = card.id().value();
    item.boardId = card.board().value();
    item.columnId = card.column().value();
    item.number = card.number();
    item.position = card.position().value();
    item.title = card.title();
    item.description = card.description().isEmpty()
        ? null
        : card.description();
    item.typeId = card.type().map(CardTypeId::value).orElse(null);
    item.fields = card.fields().isEmpty()
        ? null
        : FieldsJson.write(card.fields().values());
    item.labelIds = card.labels().isEmpty()
        ? null
        : card.labels().stream().map(LabelId::value).toList();
    item.due = card.due().map(due -> due.date().toString()).orElse(null);
    item.dueDone = card.due().filter(CardDue::done).isPresent()
        ? Boolean.TRUE
        : null;
    item.checklist = card.checklist().isEmpty()
        ? null
        : ChecklistJson.write(card.checklist());
    item.assigneeId = card.assignee().map(PersonId::value).orElse(null);
    item.parentId = card.parent().map(CardId::value).orElse(null);
    item.blockedBy = card.blockers().isEmpty()
        ? null
        : card.blockers().stream().map(CardId::value).toList();
    item.relatedTo = card.relations().isEmpty()
        ? null
        : card.relations().stream().map(CardId::value).toList();
    item.children = card.children().byColumn().isEmpty()
        ? null
        : childrenOf(card.children());
    item.attachments = card.attachments() == 0 ? null : card.attachments();
    item.archivedAt = card.archival().map(archival -> archival.at().toString())
        .orElse(null);
    item.archivedWith = card.archival()
        .map(archival -> archival.root().value()).orElse(null);
    item.revision = stored.value();
    item.runId = card.run().map(run -> run.run().value()).orElse(null);
    item.runReservation = card.run().map(RunJson::write).orElse(null);
    card.delegation().ifPresent(item::delegate);
    item.capacityWait = card.capacityWait().map(WaitJson::write).orElse(null);
    return item;
  }

  private void delegate(StepDelegation delegation) {
    delegatedTaskId = delegation.task().value();
    delegatedOwnerId = delegation.owner().value();
    delegatedRunId = delegation.run().value();
    delegationEnded = delegation.ended() ? Boolean.TRUE : null;
  }

  private void placeInIndex(WorkspaceId workspace, Card card) {
    if (card.archival().isEmpty()) {
      gsi1pk = BoardTable.cardsOf(workspace, card.board(), card.column());
      gsi1sk = BoardTable.cardInColumn(card.position(), card.id());
      return;
    }
    Archival archival = card.archival().get();
    if (archival.isRoot(card.id())) {
      gsi1pk = BoardTable.archiveOf(workspace, card.board());
      gsi1sk = BoardTable.archivedAt(archival.at(), card.id());
    }
  }

  Card toCard() {
    return new Card(new CardId(cardId), new BoardId(boardId),
        new ColumnId(columnId), number, new Position(position), title,
        description, Optional.ofNullable(typeId).map(CardTypeId::new),
        fields == null
            ? CardFieldValues.none()
            : new CardFieldValues(FieldsJson.read(fields)),
        labelsOf(labelIds), dueOf(due, dueDone),
        checklist == null ? Checklist.none() : ChecklistJson.read(checklist),
        Optional.ofNullable(assigneeId).map(PersonId::new),
        Optional.ofNullable(parentId).map(CardId::new), cardIdsOf(blockedBy),
        cardIdsOf(relatedTo), childCountsOf(children),
        attachments == null ? 0 : attachments,
        archivalOf(archivedAt, archivedWith), new Revision(revision),
        RunJson.read(runId, runReservation), delegationOf(),
        WaitJson.read(capacityWait));
  }

  private Optional<StepDelegation> delegationOf() {
    if (delegatedTaskId == null) {
      return Optional.empty();
    }
    return Optional.of(new StepDelegation(new TaskId(delegatedTaskId),
        new CardId(delegatedOwnerId), new RunId(delegatedRunId),
        Boolean.TRUE.equals(delegationEnded)));
  }

  private static Optional<Archival> archivalOf(String at, String with) {
    if (at == null) {
      return Optional.empty();
    }
    return Optional.of(new Archival(Instant.parse(at), new CardId(with)));
  }

  private static Map<String, Integer> childrenOf(ChildCounts counts) {
    Map<String, Integer> stored = new HashMap<>();
    for (Map.Entry<ColumnId, Integer> entry : counts.byColumn().entrySet()) {
      stored.put(entry.getKey().value(), entry.getValue());
    }
    return stored;
  }

  private static ChildCounts childCountsOf(Map<String, Integer> stored) {
    if (stored == null) {
      return ChildCounts.none();
    }
    Map<ColumnId, Integer> counts = new HashMap<>();
    for (Map.Entry<String, Integer> entry : stored.entrySet()) {
      counts.put(new ColumnId(entry.getKey()), entry.getValue());
    }
    return new ChildCounts(counts);
  }

  private static List<CardId> cardIdsOf(List<String> stored) {
    if (stored == null) {
      return List.of();
    }
    return stored.stream().map(CardId::new).toList();
  }

  private static List<LabelId> labelsOf(List<String> stored) {
    if (stored == null) {
      return List.of();
    }
    return stored.stream().map(LabelId::new).toList();
  }

  private static Optional<CardDue> dueOf(String date, Boolean done) {
    if (date == null) {
      return Optional.empty();
    }
    return Optional
        .of(new CardDue(LocalDate.parse(date), Boolean.TRUE.equals(done)));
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

  @DynamoDbSecondaryPartitionKey(indexNames = BoardTable.BY_COLUMN_INDEX)
  public String getGsi1pk() {
    return gsi1pk;
  }

  public void setGsi1pk(String gsi1pk) {
    this.gsi1pk = gsi1pk;
  }

  @DynamoDbSecondarySortKey(indexNames = BoardTable.BY_COLUMN_INDEX)
  public String getGsi1sk() {
    return gsi1sk;
  }

  public void setGsi1sk(String gsi1sk) {
    this.gsi1sk = gsi1sk;
  }

  public String getCardId() {
    return cardId;
  }

  public void setCardId(String cardId) {
    this.cardId = cardId;
  }

  public String getBoardId() {
    return boardId;
  }

  public void setBoardId(String boardId) {
    this.boardId = boardId;
  }

  public String getColumnId() {
    return columnId;
  }

  public void setColumnId(String columnId) {
    this.columnId = columnId;
  }

  public Long getNumber() {
    return number;
  }

  public void setNumber(Long number) {
    this.number = number;
  }

  public String getPosition() {
    return position;
  }

  public void setPosition(String position) {
    this.position = position;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public String getTypeId() {
    return typeId;
  }

  public void setTypeId(String typeId) {
    this.typeId = typeId;
  }

  public String getFields() {
    return fields;
  }

  public void setFields(String fields) {
    this.fields = fields;
  }

  public List<String> getLabelIds() {
    return labelIds;
  }

  public void setLabelIds(List<String> labelIds) {
    this.labelIds = labelIds;
  }

  public String getDue() {
    return due;
  }

  public void setDue(String due) {
    this.due = due;
  }

  public Boolean getDueDone() {
    return dueDone;
  }

  public void setDueDone(Boolean dueDone) {
    this.dueDone = dueDone;
  }

  public String getChecklist() {
    return checklist;
  }

  public void setChecklist(String checklist) {
    this.checklist = checklist;
  }

  public String getAssigneeId() {
    return assigneeId;
  }

  public void setAssigneeId(String assigneeId) {
    this.assigneeId = assigneeId;
  }

  public String getParentId() {
    return parentId;
  }

  public void setParentId(String parentId) {
    this.parentId = parentId;
  }

  public List<String> getBlockedBy() {
    return blockedBy;
  }

  public void setBlockedBy(List<String> blockedBy) {
    this.blockedBy = blockedBy;
  }

  public List<String> getRelatedTo() {
    return relatedTo;
  }

  public void setRelatedTo(List<String> relatedTo) {
    this.relatedTo = relatedTo;
  }

  public Map<String, Integer> getChildren() {
    return children;
  }

  public void setChildren(Map<String, Integer> children) {
    this.children = children;
  }

  public Integer getAttachments() {
    return attachments;
  }

  public void setAttachments(Integer attachments) {
    this.attachments = attachments;
  }

  public String getArchivedAt() {
    return archivedAt;
  }

  public void setArchivedAt(String archivedAt) {
    this.archivedAt = archivedAt;
  }

  public String getArchivedWith() {
    return archivedWith;
  }

  public void setArchivedWith(String archivedWith) {
    this.archivedWith = archivedWith;
  }

  public Long getRevision() {
    return revision;
  }

  public void setRevision(Long revision) {
    this.revision = revision;
  }

  public String getRunId() {
    return runId;
  }

  public void setRunId(String runId) {
    this.runId = runId;
  }

  public String getRunReservation() {
    return runReservation;
  }

  public String getDelegatedTaskId() {
    return delegatedTaskId;
  }

  public void setDelegatedTaskId(String delegatedTaskId) {
    this.delegatedTaskId = delegatedTaskId;
  }

  public String getDelegatedOwnerId() {
    return delegatedOwnerId;
  }

  public void setDelegatedOwnerId(String delegatedOwnerId) {
    this.delegatedOwnerId = delegatedOwnerId;
  }

  public String getDelegatedRunId() {
    return delegatedRunId;
  }

  public void setDelegatedRunId(String delegatedRunId) {
    this.delegatedRunId = delegatedRunId;
  }

  public void setRunReservation(String runReservation) {
    this.runReservation = runReservation;
  }

  public Boolean getDelegationEnded() {
    return delegationEnded;
  }

  public void setDelegationEnded(Boolean delegationEnded) {
    this.delegationEnded = delegationEnded;
  }

  public String getCapacityWait() {
    return capacityWait;
  }

  public void setCapacityWait(String capacityWait) {
    this.capacityWait = capacityWait;
  }
}
