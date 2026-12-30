package dev.processplatform.assistance.core.application.service;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionActivity;
import dev.processplatform.assistance.core.domain.model.SuggestionControl;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.SuggestionStage;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.SuggestionProgress;
import io.smallrye.mutiny.Uni;

/**
 * O progresso de uma execução, que guarda em memória a etapa em que ela está
 * para o relatório dizer onde parou sem reler a sugestão.
 *
 * <p>
 * WHY: a gravação da etapa é informativa e pode falhar; vale o que a execução
 * fazia.
 */
final class StageTrail implements SuggestionProgress {

  record Mark(SuggestionStage stage, String tool) {
  }

  private final SuggestionProgress progress;
  private final AtomicReference<Mark> mark;

  StageTrail(SuggestionProgress progress, SuggestionActivity recorded) {
    this.progress = progress;
    this.mark = new AtomicReference<>(
        new Mark(recorded.stage(), recorded.tool()));
  }

  Mark mark() {
    return mark.get();
  }

  /**
   * NOTE: a posse tomada tira da fila só quem ainda não tinha saído dela; a
   * repetição continua na etapa em que parou.
   */
  void claimed() {
    mark.updateAndGet(current -> current.stage() == SuggestionStage.QUEUED
        ? new Mark(SuggestionStage.READING, null)
        : current);
  }

  @Override
  public Uni<List<SuggestionPart>> parts(WorkspaceId workspace,
      SuggestionId id) {
    return progress.parts(workspace, id);
  }

  @Override
  public Uni<Boolean> append(Suggestion attempted, SuggestionPart part,
      Instant leaseEnd) {
    return progress.append(attempted, part, leaseEnd).invoke(written -> {
      if (written.booleanValue()) {
        mark.set(new Mark(SuggestionStage.ASSEMBLING, null));
      }
    });
  }

  @Override
  public Uni<Boolean> renew(Suggestion attempted, Instant leaseEnd) {
    return progress.renew(attempted, leaseEnd);
  }

  @Override
  public Uni<Boolean> enter(Suggestion attempted, SuggestionStage stage,
      String tool) {
    mark.set(new Mark(stage, tool));
    return progress.enter(attempted, stage, tool);
  }

  @Override
  public Uni<SuggestionControl> control(WorkspaceId workspace,
      SuggestionId id) {
    return progress.control(workspace, id);
  }
}
