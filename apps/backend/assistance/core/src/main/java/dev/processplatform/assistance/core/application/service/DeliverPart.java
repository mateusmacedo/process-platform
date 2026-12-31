package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.util.Map;
import java.util.Objects;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.GateReason;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.port.out.SuggestionProgress;
import dev.processplatform.inference.domain.model.ToolResult;
import io.smallrye.mutiny.Uni;

/**
 * Confere uma parte, numera e grava. A recusada volta ao modelo como resultado,
 * com o motivo, e não é gravada.
 */
public final class DeliverPart {

  public record Command(Suggestion attempted, SuggestionPart part) {

    public Command {
      Objects.requireNonNull(attempted, "attempted");
      Objects.requireNonNull(part, "part");
    }
  }

  private final SuggestionProgress progress;
  private final AnswerLimits limits;
  private final Clock clock;
  private final ExpressionEngine dialect;

  public DeliverPart(SuggestionProgress progress, AnswerLimits limits,
      Clock clock) {
    this(progress, limits, clock, null);
  }

  public DeliverPart(SuggestionProgress progress, AnswerLimits limits,
      Clock clock, ExpressionEngine dialect) {
    this.dialect = dialect;
    this.progress = Objects.requireNonNull(progress, "progress");
    this.limits = Objects.requireNonNull(limits, "limits");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<ToolResult> execute(Command command) {
    Suggestion attempted = command.attempted();
    return progress.parts(attempted.workspace(), attempted.id())
        .flatMap(
            received -> attempted.refusalOf(command.part(), received, dialect)
                .map(reason -> Uni.createFrom()
                    .item(ToolResult.refused(reason.value())))
                .orElseGet(() -> store(attempted,
                    Suggestion.next(command.part(), received))));
  }

  private Uni<ToolResult> store(Suggestion attempted, SuggestionPart part) {
    return progress
        .append(attempted, part, limits.leaseEnd(clock.instant()))
        .map(written -> written.booleanValue()
            ? ToolResult.of(Map.of("seq", part.seq()))
            : ToolResult.refused(GateReason.LEASE_LOST.value()));
  }
}
