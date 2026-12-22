package dev.processplatform.board.persistence;

import java.time.Instant;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationScope;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.Revision;
import dev.processplatform.board.core.domain.model.ScheduledAutomation;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondaryPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondarySortKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * A automação na partição do quadro. A definição vai como texto JSON
 * ({@link AutomationJson}), e a revisão é a da automação.
 */
@DynamoDbBean
public class AutomationItem {

  private String pk;
  private String sk;
  private String automationId;
  private String workspaceId;
  private String boardId;
  private String scope;
  private String gsi6pk;
  private String gsi6sk;
  private String name;
  private Boolean enabled;
  private String definition;
  private String createdAt;
  private String createdBy;
  private String updatedAt;
  private String updatedBy;
  private Long revision;

  static AutomationItem of(WorkspaceId workspace, Automation automation,
      Revision stored) {
    AutomationItem item = new AutomationItem();
    item.pk = BoardTable.board(workspace, automation.board());
    item.sk = BoardTable.automation(automation.id());
    item.automationId = automation.id().value();
    item.workspaceId = workspace.value();
    item.boardId = automation.board().value();
    item.scope = automation.scope().name();
    item.name = automation.definition().name();
    item.enabled = automation.definition().enabled();
    item.definition = AutomationJson.write(automation.definition());
    item.createdAt = automation.createdAt().toString();
    item.createdBy = automation.createdBy();
    item.updatedAt = automation.updatedAt().toString();
    item.updatedBy = automation.updatedBy();
    item.revision = stored.value();
    scheduleOf(automation).ifPresent(next -> {
      item.gsi6pk = BoardTable.SCHEDULE_PARTITION;
      item.gsi6sk = BoardTable.fireAt(next);
    });
    return item;
  }

  /**
   * NOTE: o "agora" da grade é o instante da gravação ({@code updatedAt}), que
   * o caso de uso já carrega; assim, salvar, ligar e avançar usam a mesma
   * grade, e a persistência não lê relógio.
   */
  private static Optional<Instant> scheduleOf(Automation automation) {
    if (!automation.definition().enabled()
        || !(automation.definition()
            .trigger() instanceof AutomationTrigger.Schedule schedule)) {
      return Optional.empty();
    }
    return Optional.of(schedule.nextFireAfter(automation.createdAt(),
        automation.updatedAt()));
  }

  Automation toAutomation(WorkspaceId workspace) {
    return new Automation(new AutomationId(automationId),
        new BoardId(boardId), workspace, AutomationScope.valueOf(scope),
        AutomationJson.read(name, enabled, definition),
        Instant.parse(createdAt), createdBy, Instant.parse(updatedAt),
        updatedBy, new Revision(revision));
  }

  ScheduledAutomation toScheduled() {
    return new ScheduledAutomation(new WorkspaceId(workspaceId),
        new BoardId(boardId), new AutomationId(automationId),
        Instant.parse(gsi6sk));
  }

  @DynamoDbSecondaryPartitionKey(indexNames = BoardTable.SCHEDULE_INDEX)
  public String getGsi6pk() {
    return gsi6pk;
  }

  public void setGsi6pk(String gsi6pk) {
    this.gsi6pk = gsi6pk;
  }

  @DynamoDbSecondarySortKey(indexNames = BoardTable.SCHEDULE_INDEX)
  public String getGsi6sk() {
    return gsi6sk;
  }

  public void setGsi6sk(String gsi6sk) {
    this.gsi6sk = gsi6sk;
  }

  public String getWorkspaceId() {
    return workspaceId;
  }

  public void setWorkspaceId(String workspaceId) {
    this.workspaceId = workspaceId;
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

  public String getAutomationId() {
    return automationId;
  }

  public void setAutomationId(String automationId) {
    this.automationId = automationId;
  }

  public String getBoardId() {
    return boardId;
  }

  public void setBoardId(String boardId) {
    this.boardId = boardId;
  }

  public String getScope() {
    return scope;
  }

  public void setScope(String scope) {
    this.scope = scope;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public Boolean getEnabled() {
    return enabled;
  }

  public void setEnabled(Boolean enabled) {
    this.enabled = enabled;
  }

  public String getDefinition() {
    return definition;
  }

  public void setDefinition(String definition) {
    this.definition = definition;
  }

  public String getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(String createdAt) {
    this.createdAt = createdAt;
  }

  public String getCreatedBy() {
    return createdBy;
  }

  public void setCreatedBy(String createdBy) {
    this.createdBy = createdBy;
  }

  public String getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(String updatedAt) {
    this.updatedAt = updatedAt;
  }

  public String getUpdatedBy() {
    return updatedBy;
  }

  public void setUpdatedBy(String updatedBy) {
    this.updatedBy = updatedBy;
  }

  public Long getRevision() {
    return revision;
  }

  public void setRevision(Long revision) {
    this.revision = revision;
  }
}
