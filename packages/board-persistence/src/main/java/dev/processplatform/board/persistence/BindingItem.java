package dev.processplatform.board.persistence;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.board.core.domain.model.AutomatedMoveAtCapacity;
import dev.processplatform.board.core.domain.model.BindingKey;
import dev.processplatform.board.core.domain.model.BindingTerms;
import dev.processplatform.board.core.domain.model.BindingTrigger;
import dev.processplatform.board.core.domain.model.BindingTriggerKind;
import dev.processplatform.board.core.domain.model.BoardBindingVersion;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CardTypeId;
import dev.processplatform.board.core.domain.model.CardTypeMatch;
import dev.processplatform.board.core.domain.model.ColumnId;
import dev.processplatform.board.core.domain.model.ManualColumnChanges;
import dev.processplatform.board.core.domain.model.MilestoneColumn;
import dev.processplatform.board.core.domain.model.ProcessStart;
import dev.processplatform.board.core.domain.model.ProcessVersionRef;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * Uma versão do vínculo na partição do quadro: a em uso, em
 * {@code BINDING#<chave>}, e cada versão, em
 * {@code BINDINGVERSION#<chave>#<versão>}. {@code revision} é o número da
 * versão, e os marcos vão em texto JSON, que guarda a ordem deles.
 * {@code inactive} só existe, verdadeiro, na versão que a remoção gravou; o
 * item sem ele é de uma versão em uso. {@code onAutomatedMoveAtCapacity}
 * ausente, nas versões gravadas antes da opção, vale {@code exceed}.
 * {@code trigger} só existe no vínculo por evento, com os Inícios da versão
 * do processo em {@code eventStarts}, e {@code startNodeId}, no vínculo por
 * coluna que escolheu o Início; o item sem eles é o de um vínculo por coluna
 * que começa pelo único Início sem gatilho.
 */
@DynamoDbBean
public class BindingItem {

  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<List<Milestone>> MILESTONE_ENTRIES = new TypeReference<>() {
  };

  private static final TypeReference<List<Start>> START_ENTRIES = new TypeReference<>() {
  };

  record Milestone(String milestone, String columnId) {
  }

  /** Um Início por evento; no tempo, {@code eventName} é nulo. */
  record Start(String nodeId, String name, String kind, String definitionId,
      String eventName) {

    static Start of(ProcessStart start) {
      return new Start(start.nodeId(), start.name(), start.kind().value(),
          start.definitionId().orElse(null), start.eventName().orElse(null));
    }

    ProcessStart toStart() {
      return new ProcessStart(nodeId, name,
          ProcessStart.Kind.of(kind).orElseThrow(),
          Optional.ofNullable(definitionId), Optional.ofNullable(eventName));
    }
  }

  private String pk;
  private String sk;
  private String boardId;
  private String bindingKey;
  private long revision;
  private String triggerColumnId;
  private String cardTypeMatch;
  private String cardTypeId;
  private String processId;
  private int processVersion;
  private String milestones;
  private List<String> guardedColumnIds;
  private String manualColumnChanges;
  private String onAutomatedMoveAtCapacity;
  private String activatedBy;
  private String activatedAt;
  private Boolean inactive;
  private String trigger;
  private String startNodeId;
  private String eventStarts;

  /** A versão em uso do vínculo, a que a leitura dos vínculos do quadro lê. */
  static BindingItem inUse(WorkspaceId workspace, BoardBindingVersion binding) {
    BindingItem item = of(workspace, binding);
    item.sk = BoardTable.binding(binding.key());
    return item;
  }

  /** A versão guardada, que não muda depois de gravada. */
  static BindingItem kept(WorkspaceId workspace, BoardBindingVersion binding) {
    BindingItem item = of(workspace, binding);
    item.sk = BoardTable.bindingVersion(binding.key(), binding.version());
    return item;
  }

  private static BindingItem of(WorkspaceId workspace,
      BoardBindingVersion binding) {
    BindingTerms terms = binding.terms();
    BindingTrigger starter = terms.trigger();
    BindingItem item = new BindingItem();
    item.pk = BoardTable.board(workspace, binding.board());
    item.boardId = binding.board().value();
    item.bindingKey = binding.key().value();
    item.revision = binding.version();
    item.triggerColumnId = starter.column().value();
    item.cardTypeMatch = starter.cardType().kind().value();
    item.cardTypeId = starter.cardType().type().map(CardTypeId::value)
        .orElse(null);
    if (starter instanceof BindingTrigger.ByColumn byColumn) {
      item.startNodeId = byColumn.start().orElse(null);
    } else {
      item.trigger = starter.value();
      item.eventStarts = writeStarts(binding.eventStarts());
    }
    item.processId = terms.process().processId();
    item.processVersion = terms.process().number();
    item.milestones = writeMilestones(terms.milestones());
    item.guardedColumnIds = terms.guarded().isEmpty()
        ? null
        : terms.guarded().stream().map(ColumnId::value).toList();
    item.manualColumnChanges = terms.manualChanges().value();
    item.onAutomatedMoveAtCapacity = terms.atCapacity().value();
    item.activatedBy = binding.activatedBy();
    item.activatedAt = binding.activatedAt().toString();
    item.inactive = binding.active() ? null : Boolean.TRUE;
    return item;
  }

  BoardBindingVersion toBinding() {
    List<ColumnId> guarded = new ArrayList<>();
    if (guardedColumnIds != null) {
      for (String column : guardedColumnIds) {
        guarded.add(new ColumnId(column));
      }
    }
    BindingTerms terms = new BindingTerms(starter(),
        new ProcessVersionRef(processId, processVersion),
        readMilestones(milestones), guarded,
        ManualColumnChanges.of(manualColumnChanges),
        onAutomatedMoveAtCapacity == null
            ? AutomatedMoveAtCapacity.EXCEED
            : AutomatedMoveAtCapacity.of(onAutomatedMoveAtCapacity));
    return new BoardBindingVersion(new BoardId(boardId),
        new BindingKey(bindingKey), Math.toIntExact(revision), terms,
        activatedBy, Instant.parse(activatedAt),
        !Boolean.TRUE.equals(inactive), readStarts(eventStarts));
  }

  private BindingTrigger starter() {
    ColumnId column = new ColumnId(triggerColumnId);
    if (BindingTriggerKind.EVENT.value().equals(trigger)) {
      return new BindingTrigger.ByEvent(column);
    }
    CardTypeMatch match = new CardTypeMatch(
        CardTypeMatch.Kind.of(cardTypeMatch),
        Optional.ofNullable(cardTypeId).map(CardTypeId::new));
    return new BindingTrigger.ByColumn(column, match,
        Optional.ofNullable(startNodeId));
  }

  private static String writeStarts(List<ProcessStart> starts) {
    try {
      return JSON
          .writeValueAsString(starts.stream().map(Start::of).toList());
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("inícios sem forma de JSON", unexpected);
    }
  }

  private static List<ProcessStart> readStarts(String json) {
    if (json == null) {
      return List.of();
    }
    try {
      return JSON.readValue(json, START_ENTRIES).stream().map(Start::toStart)
          .toList();
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("inícios gravados fora do JSON",
          unexpected);
    }
  }

  private static String writeMilestones(List<MilestoneColumn> targets) {
    List<Milestone> entries = new ArrayList<>();
    for (MilestoneColumn target : targets) {
      entries.add(new Milestone(target.milestone(), target.column().value()));
    }
    try {
      return JSON.writeValueAsString(entries);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("marcos sem forma de JSON", unexpected);
    }
  }

  private static List<MilestoneColumn> readMilestones(String json) {
    List<Milestone> entries;
    try {
      entries = JSON.readValue(json, MILESTONE_ENTRIES);
    } catch (JsonProcessingException unexpected) {
      throw new IllegalStateException("marcos gravados fora do JSON",
          unexpected);
    }
    List<MilestoneColumn> targets = new ArrayList<>();
    for (Milestone entry : entries) {
      targets.add(new MilestoneColumn(entry.milestone(),
          new ColumnId(entry.columnId())));
    }
    return targets;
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

  public String getBoardId() {
    return boardId;
  }

  public void setBoardId(String boardId) {
    this.boardId = boardId;
  }

  public String getBindingKey() {
    return bindingKey;
  }

  public void setBindingKey(String bindingKey) {
    this.bindingKey = bindingKey;
  }

  public long getRevision() {
    return revision;
  }

  public void setRevision(long revision) {
    this.revision = revision;
  }

  public String getTriggerColumnId() {
    return triggerColumnId;
  }

  public void setTriggerColumnId(String triggerColumnId) {
    this.triggerColumnId = triggerColumnId;
  }

  public String getCardTypeMatch() {
    return cardTypeMatch;
  }

  public void setCardTypeMatch(String cardTypeMatch) {
    this.cardTypeMatch = cardTypeMatch;
  }

  public String getCardTypeId() {
    return cardTypeId;
  }

  public void setCardTypeId(String cardTypeId) {
    this.cardTypeId = cardTypeId;
  }

  public String getProcessId() {
    return processId;
  }

  public void setProcessId(String processId) {
    this.processId = processId;
  }

  public int getProcessVersion() {
    return processVersion;
  }

  public void setProcessVersion(int processVersion) {
    this.processVersion = processVersion;
  }

  public String getMilestones() {
    return milestones;
  }

  public void setMilestones(String milestones) {
    this.milestones = milestones;
  }

  public List<String> getGuardedColumnIds() {
    return guardedColumnIds;
  }

  public void setGuardedColumnIds(List<String> guardedColumnIds) {
    this.guardedColumnIds = guardedColumnIds;
  }

  public String getManualColumnChanges() {
    return manualColumnChanges;
  }

  public void setManualColumnChanges(String manualColumnChanges) {
    this.manualColumnChanges = manualColumnChanges;
  }

  public String getOnAutomatedMoveAtCapacity() {
    return onAutomatedMoveAtCapacity;
  }

  public void setOnAutomatedMoveAtCapacity(String onAutomatedMoveAtCapacity) {
    this.onAutomatedMoveAtCapacity = onAutomatedMoveAtCapacity;
  }

  public String getActivatedBy() {
    return activatedBy;
  }

  public void setActivatedBy(String activatedBy) {
    this.activatedBy = activatedBy;
  }

  public String getActivatedAt() {
    return activatedAt;
  }

  public void setActivatedAt(String activatedAt) {
    this.activatedAt = activatedAt;
  }

  public Boolean getInactive() {
    return inactive;
  }

  public void setInactive(Boolean inactive) {
    this.inactive = inactive;
  }

  public String getTrigger() {
    return trigger;
  }

  public void setTrigger(String trigger) {
    this.trigger = trigger;
  }

  public String getStartNodeId() {
    return startNodeId;
  }

  public void setStartNodeId(String startNodeId) {
    this.startNodeId = startNodeId;
  }

  public String getEventStarts() {
    return eventStarts;
  }

  public void setEventStarts(String eventStarts) {
    this.eventStarts = eventStarts;
  }
}
