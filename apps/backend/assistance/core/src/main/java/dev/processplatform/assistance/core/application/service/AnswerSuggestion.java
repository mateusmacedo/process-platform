package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import dev.processplatform.assistance.core.RecordTooLarge;
import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.LoopSummary;
import dev.processplatform.assistance.core.domain.model.Proposal;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionReport;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.MemberPermissions;
import dev.processplatform.assistance.core.domain.port.out.OpenRequestStore;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.assistance.core.domain.port.out.SpendReservations;
import dev.processplatform.assistance.core.domain.port.out.Spending;
import dev.processplatform.assistance.core.domain.port.out.SuggestionProgress;
import dev.processplatform.assistance.core.domain.port.out.SuggestionTools;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import dev.processplatform.assistance.core.domain.port.out.WorkspaceClosures;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Uni;

/**
 * Responde uma sugestão da fila: toma a posse, deixa o modelo montar a proposta
 * por partes com as ferramentas e grava o desfecho. Tenta de novo, dentro do
 * prazo e do limite de tentativas, quando o fornecedor ou o acesso não
 * respondem.
 *
 * <p>
 * NOTE: a chave do espaço, o fornecedor e o gasto são lidos antes de cada
 * chamada, e não uma vez só: o espaço pode desligar a assistência ou trocar de
 * empresa com o pedido na fila. O espaço excluído é conferido antes de cada
 * tentativa, e a vaga do pedido é devolvida em todo desfecho.
 */
public final class AnswerSuggestion {

  public record Command(WorkspaceId workspace, SuggestionId suggestion) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(suggestion, "suggestion");
    }
  }

  /** O que já se sabe da sugestão que está sendo respondida. */
  private record Progress(Suggestion suggestion, InferenceProvider provider,
      InferenceUsage usage, List<SuggestionFailure> retriedAfter,
      LoopSummary loop, long overrunMicros, StageTrail trail) {

    Progress attempting(Suggestion attempted, InferenceProvider current) {
      return new Progress(attempted, current, usage, retriedAfter, loop,
          overrunMicros, trail);
    }

    Progress after(SuggestionGeneration.Generated generated) {
      return new Progress(suggestion, provider, generated.usage(), retriedAfter,
          generated.loop(), overrunMicros + generated.overrunMicros(), trail);
    }

    Progress retrying(SuggestionFailure reason) {
      List<SuggestionFailure> reasons = new ArrayList<>(retriedAfter);
      reasons.add(reason);
      return new Progress(suggestion, provider, usage, List.copyOf(reasons),
          loop, overrunMicros, trail);
    }
  }

  private final SettingsStore settings;
  private final Suggestions suggestions;
  private final Spending spending;
  private final SuggestionProgress suggestionProgress;
  private final SuggestionGeneration generation;
  private final WorkspaceClosures closures;
  private final ReleaseRequestSlot releaseSlot;
  private final AnswerLimits limits;
  private final Clock clock;

  public AnswerSuggestion(SettingsStore settings, Suggestions suggestions,
      SuggestionProgress suggestionProgress, Spending spending,
      SpendReservations reservations, MemberPermissions permissions,
      TurnInference inference, SuggestionTools tools,
      OpenRequestStore openRequests, WorkspaceClosures closures,
      AnswerLimits limits, Clock clock) {
    this.settings = Objects.requireNonNull(settings, "settings");
    this.suggestions = Objects.requireNonNull(suggestions, "suggestions");
    this.spending = Objects.requireNonNull(spending, "spending");
    this.suggestionProgress = Objects.requireNonNull(suggestionProgress,
        "suggestionProgress");
    this.generation = new SuggestionGeneration(settings,
        reservations, permissions, inference, tools, limits, clock);
    this.limits = Objects.requireNonNull(limits, "limits");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.closures = Objects.requireNonNull(closures, "closures");
    this.releaseSlot = new ReleaseRequestSlot(openRequests, clock);
  }

  /** O que aconteceu, ou um item nulo quando a sugestão não existe mais. */
  public Uni<SuggestionReport> execute(Command command) {
    return suggestions.find(command.workspace(), command.suggestion())
        .onItem().ifNotNull().transformToUni(this::answer);
  }

  private Uni<SuggestionReport> answer(Suggestion suggestion) {
    Progress progress = new Progress(suggestion, null, InferenceUsage.NONE,
        List.of(), LoopSummary.NONE, 0,
        new StageTrail(suggestionProgress, suggestion.activity()));
    if (!suggestion.isPending()) {
      return reported(progress, SuggestionReport.ALREADY_CONCLUDED);
    }
    if (suggestion.isHeldAt(clock.instant())) {
      return reported(progress, SuggestionReport.IN_PROGRESS);
    }
    return attempt(progress);
  }

  private Uni<SuggestionReport> attempt(Progress progress) {
    Suggestion suggestion = progress.suggestion();
    Instant now = clock.instant();
    if (!suggestion.isAwaitedAt(now)
        || suggestion.attempts() >= limits.attempts()) {
      return fail(progress, SuggestionFailure.TIMED_OUT);
    }
    return closures.isClosed(suggestion.workspace())
        .flatMap(closed -> closed
            ? fail(progress, SuggestionFailure.WORKSPACE_DELETED)
            : gated(progress, now));
  }

  private Uni<SuggestionReport> gated(Progress progress, Instant now) {
    Suggestion suggestion = progress.suggestion();
    return settings.of(suggestion.workspace()).flatMap(current -> {
      if (!current.covers(suggestion.requestedAt())) {
        return fail(progress, SuggestionFailure.ASSISTANCE_DISABLED);
      }
      return spending.of(suggestion.workspace(), now)
          .flatMap(spend -> spend.isExhausted()
              ? fail(progress, SuggestionFailure.SPEND_LIMIT_REACHED)
              : claim(progress.attempting(
                  suggestion.attempted(limits.leaseEnd(clock.instant())),
                  current.provider())));
    });
  }

  private Uni<SuggestionReport> claim(Progress progress) {
    return suggestions.claim(progress.suggestion())
        .invoke(claimed -> {
          if (claimed) {
            progress.trail().claimed();
          }
        })
        .flatMap(claimed -> claimed
            ? ask(progress)
            : reported(progress, SuggestionReport.IN_PROGRESS));
  }

  private Uni<SuggestionReport> ask(Progress progress) {
    return generation
        .run(progress.suggestion(), progress.provider(), progress.usage(),
            progress.loop(), progress.trail())
        .flatMap(generated -> settle(progress.after(generated),
            generated.outcome()))
        .onFailure(RecordTooLarge.class)
        .recoverWithUni(() -> fail(progress,
            SuggestionFailure.RECORD_TOO_LARGE));
  }

  private Uni<SuggestionReport> settle(Progress progress,
      SuggestionOutcome outcome) {
    Suggestion suggestion = progress.suggestion();
    return switch (outcome) {
      case SuggestionOutcome.Accepted accepted ->
        conclude(progress, suggestion.ready(accepted.proposal()));
      case SuggestionOutcome.Cancelled cancelled ->
        conclude(progress, suggestion.cancelled());
      case SuggestionOutcome.Failed failed -> fail(progress, failed.reason());
      case SuggestionOutcome.Retryable retryable ->
        retry(progress, retryable.reason(), retryable.retryAfter());
      case SuggestionOutcome.HeldElsewhere held ->
        reported(progress, SuggestionReport.IN_PROGRESS);
      case SuggestionOutcome.EndedElsewhere ended ->
        reported(progress, SuggestionReport.ALREADY_CONCLUDED);
    };
  }

  // WHY: repetir antes do tempo que o fornecedor pediu só gasta tentativa.
  private Uni<SuggestionReport> retry(Progress progress,
      SuggestionFailure reason, Duration retryAfter) {
    Suggestion suggestion = progress.suggestion();
    if (suggestion.attempts() >= limits.attempts() || (retryAfter.isPositive()
        && !suggestion.isAwaitedAt(clock.instant().plus(retryAfter)))) {
      return fail(progress, reason);
    }
    Duration pause = retryAfter.compareTo(limits.retryPause()) > 0
        ? retryAfter
        : limits.retryPause();
    return Uni.createFrom().item(progress.retrying(reason))
        .onItem().delayIt().by(pause).flatMap(this::attempt);
  }

  private Uni<SuggestionReport> fail(Progress progress,
      SuggestionFailure reason) {
    return conclude(progress, progress.suggestion().failed(reason));
  }

  private Uni<SuggestionReport> conclude(Progress progress,
      Suggestion concluded) {
    String outcome = concluded.failure() == null
        ? concluded.status().value()
        : concluded.failure().value();
    return suggestions.concludeAttempt(concluded)
        .call(written -> written
            ? discardUnwanted(concluded).chain(() -> freeSlot(concluded))
            : freeSlotOfTheEnded(concluded))
        .flatMap(written -> written
            ? reported(progress, outcome, concluded.proposal())
            : reported(progress, SuggestionReport.ALREADY_CONCLUDED));
  }

  // WHY: quem cancelou ou perdeu a permissão não volta a ver as partes, que
  // carregam trechos do texto da pessoa; na pronta e nas demais falhas elas
  // ficam até a validade.
  private Uni<Void> discardUnwanted(Suggestion concluded) {
    boolean unwanted = concluded.status() == SuggestionStatus.CANCELLED
        || concluded.failure() == SuggestionFailure.PERMISSION_REVOKED
        || concluded.failure() == SuggestionFailure.WORKSPACE_DELETED;
    return unwanted
        ? suggestions.discardParts(concluded.workspace(), concluded.id())
        : Uni.createFrom().voidItem();
  }

  // WHY: a que não se gravou porque outra execução a tomou continua aberta, e a
  // vaga dela também.
  private Uni<Void> freeSlotOfTheEnded(Suggestion refused) {
    return suggestions.find(refused.workspace(), refused.id())
        .flatMap(found -> found != null && found.isPending()
            ? Uni.createFrom().voidItem()
            : freeSlot(refused));
  }

  private Uni<Void> freeSlot(Suggestion suggestion) {
    return releaseSlot.execute(new ReleaseRequestSlot.Command(
        suggestion.workspace(), suggestion.person(), suggestion.id()));
  }

  private Uni<SuggestionReport> reported(Progress progress, String outcome) {
    return reported(progress, outcome, null);
  }

  /** WHY: o aviso e a mudança só contam quando a proposta foi gravada. */
  private Uni<SuggestionReport> reported(Progress progress, String outcome,
      Proposal written) {
    Suggestion suggestion = progress.suggestion();
    int bypassed = written == null ? 0 : written.bypassedApprovals().size();
    int changed = written == null ? 0 : written.changedSteps().size();
    return Uni.createFrom().item(new SuggestionReport(suggestion.id(),
        suggestion.workspace(), suggestion.intent(),
        suggestion.base().draftRevision(), outcome, progress.provider(),
        progress.usage(), suggestion.attempts(), progress.retriedAfter(),
        Duration.between(suggestion.requestedAt(), clock.instant()), bypassed,
        changed, progress.loop()
            .markedPartial(written != null && written.partial()),
        progress.overrunMicros(), progress.trail().mark().stage(),
        progress.trail().mark().tool()));
  }
}
