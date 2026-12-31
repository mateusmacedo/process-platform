package dev.processplatform.assistance.consumer.evaluation;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionControl;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.SuggestionStage;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.SuggestionProgress;
import io.smallrye.mutiny.Uni;

/** O andamento de um caso só, em memória: ninguém o para nem toma a vez. */
final class CaseProgress implements SuggestionProgress {

  private final List<SuggestionPart> accepted = new ArrayList<>();

  List<SuggestionPart> accepted() {
    return List.copyOf(accepted);
  }

  @Override
  public Uni<List<SuggestionPart>> parts(WorkspaceId workspace,
      SuggestionId id) {
    return Uni.createFrom().item(this::accepted);
  }

  @Override
  public Uni<Boolean> append(Suggestion attempted, SuggestionPart part,
      Instant leaseEnd) {
    return Uni.createFrom().item(() -> accepted.add(part));
  }

  @Override
  public Uni<Boolean> renew(Suggestion attempted, Instant leaseEnd) {
    return Uni.createFrom().item(true);
  }

  @Override
  public Uni<Boolean> enter(Suggestion attempted, SuggestionStage stage,
      String tool) {
    return Uni.createFrom().item(true);
  }

  @Override
  public Uni<SuggestionControl> control(WorkspaceId workspace,
      SuggestionId id) {
    return Uni.createFrom().item(SuggestionControl.RUNNING);
  }
}
