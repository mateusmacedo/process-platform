package dev.processplatform.task.core.domain.port.out;

import java.time.Instant;

import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Quem respondia pela tarefa até a reatribuição feita no instante dado, como o
 * histórico dela guardou; a que não guardou responde ninguém.
 */
public interface FormerCandidates {

  Uni<TaskCandidates> until(WorkspaceId workspace, TaskId task,
      Instant reassignedAt);
}
