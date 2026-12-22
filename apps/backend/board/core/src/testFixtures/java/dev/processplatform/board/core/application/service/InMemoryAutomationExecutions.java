package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.board.core.domain.model.AutomationExecution;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.AutomationExecutions;
import io.smallrye.mutiny.Uni;

/** As execuções guardadas em memória, para os testes do núcleo. */
public class InMemoryAutomationExecutions implements AutomationExecutions {

  private final Map<String, AutomationExecution> stored = new LinkedHashMap<>();

  public int size() {
    return stored.size();
  }

  @Override
  public Uni<AutomationExecution> find(WorkspaceId workspace, BoardId board,
      AutomationId automation, String eventId) {
    return Uni.createFrom().item(stored.get(key(automation, eventId)));
  }

  @Override
  public Uni<AutomationExecution> recordExecution(WorkspaceId workspace,
      BoardId board,
      AutomationExecution execution, CommandContext context) {
    stored.put(key(execution.automation(), execution.eventId()), execution);
    return Uni.createFrom().item(execution);
  }

  @Override
  public Uni<Page> of(WorkspaceId workspace, BoardId board,
      AutomationId automation, String cursor, int limit) {
    List<AutomationExecution> found = new ArrayList<>();
    for (AutomationExecution execution : stored.values()) {
      if (execution.automation().equals(automation)) {
        found.add(execution);
      }
    }
    return Uni.createFrom().item(new Page(found, null));
  }

  private static String key(AutomationId automation, String eventId) {
    return automation.value() + "#" + eventId;
  }
}
