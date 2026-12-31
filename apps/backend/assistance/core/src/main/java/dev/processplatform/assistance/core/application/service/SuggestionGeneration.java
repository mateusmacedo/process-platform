package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Objects;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.GateReason;
import dev.processplatform.assistance.core.domain.model.LoopSummary;
import dev.processplatform.assistance.core.domain.model.ProposalVerdict;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.UnknownData;
import dev.processplatform.assistance.core.domain.model.SuggestionStage;
import dev.processplatform.assistance.core.domain.port.out.MemberPermissions;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.assistance.core.domain.port.out.SpendReservations;
import dev.processplatform.assistance.core.domain.port.out.SuggestionTools;
import dev.processplatform.inference.ToolLoop;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.inference.domain.model.LoopOutcome;
import dev.processplatform.inference.domain.model.LoopReport;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;
import io.smallrye.mutiny.Uni;

/**
 * Uma tentativa de gerar a proposta: o laço, a conferência do conjunto e, quando
 * ele é recusado, um único ajuste com o que sobrou dos limites.
 */
final class SuggestionGeneration {

  /** O que a tentativa deu, com o gasto e os contadores dos laços dela. */
  record Generated(SuggestionOutcome outcome, InferenceUsage usage,
      LoopSummary loop, long overrunMicros) {
  }

  private final SettingsStore settings;
  private final SpendReservations reservations;
  private final MemberPermissions permissions;
  private final TurnInference inference;
  private final SuggestionTools tools;
  private final AnswerLimits limits;
  private final Clock clock;
  private final ExpressionEngine dialect;

  SuggestionGeneration(AnswerSuggestion.Stores stores,
      MemberPermissions permissions,
      TurnInference inference, SuggestionTools tools, AnswerLimits limits,
      Clock clock, ExpressionEngine dialect) {
    this.dialect = dialect;
    this.settings = stores.settings();
    this.reservations = stores.reservations();
    this.permissions = Objects.requireNonNull(permissions, "permissions");
    this.inference = Objects.requireNonNull(inference, "inference");
    this.tools = Objects.requireNonNull(tools, "tools");
    this.limits = Objects.requireNonNull(limits, "limits");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  Uni<Generated> run(Suggestion attempted, InferenceProvider provider,
      InferenceUsage spent, LoopSummary sofar, StageTrail progress) {
    return new Attempt(attempted, provider, spent, sofar, progress).start();
  }

  private final class Attempt {

    private final Suggestion attempted;
    private final InferenceProvider provider;
    private final StageTrail progress;
    private final SuggestionTurnGate gate;
    private InferenceUsage usage;
    private LoopSummary summary;
    private boolean adjusted;
    private UnknownData uncorrected;

    private Attempt(Suggestion attempted, InferenceProvider provider,
        InferenceUsage spent, LoopSummary sofar, StageTrail progress) {
      this.attempted = attempted;
      this.provider = provider;
      this.progress = progress;
      this.gate = new SuggestionTurnGate(attempted, settings, permissions,
          reservations, progress, limits, clock);
      this.usage = spent;
      this.summary = sofar;
    }

    private Uni<Generated> start() {
      return received()
          .flatMap(parts -> loop(remaining(parts.size()),
              request(parts, null, List.of())))
          .map(outcome -> new Generated(outcome, usage, summary,
              gate.overrunMicros()));
    }

    // WHY: o teto de leituras e de partes é da sugestão, e não da tentativa; a
    // que recomeça só tem o que as anteriores deixaram.
    private LoopLimits remaining(int delivered) {
      LoopLimits whole = limits.loop();
      int read = attempted.activity().reads() + summary.reads();
      return new LoopLimits(whole.turns(), Math.max(0, whole.reads() - read),
          Math.max(0, whole.parts() - delivered), whole.consecutiveRefusals(),
          whole.readTimeout());
    }

    private Uni<List<SuggestionPart>> received() {
      return progress.parts(attempted.workspace(), attempted.id());
    }

    private TurnRequest request(List<SuggestionPart> parts,
        SuggestionFailure refusal, List<PastTurn> history) {
      return attempted.turnRequest(provider, limits, clock.instant(), parts,
          refusal, history);
    }

    private Uni<SuggestionOutcome> loop(LoopLimits loopLimits,
        TurnRequest request) {
      return new ToolLoop(inference, tools.of(attempted, progress), gate,
          loopLimits)
          .execute(request)
          .flatMap(outcome -> after(loopLimits, outcome));
    }

    private Uni<SuggestionOutcome> after(LoopLimits loopLimits,
        LoopOutcome outcome) {
      LoopReport report = outcome.report();
      usage = usage.plus(report.usage());
      summary = summary.plus(report);
      uncorrected = UncorrectedData.after(uncorrected, outcome.history());
      return switch (report.end()) {
        case FINISHED -> review(loopLimits, outcome);
        case GATE -> gated(GateReason.of(report.gateReason()));
        case PROVIDER -> done(providerFailure(report));
        case PART_LIMIT, TURN_LIMIT ->
          done(new SuggestionOutcome.Failed(SuggestionFailure.ANSWER_TOO_LONG));
        case REPEATED_REFUSALS ->
          done(refusedBy(SuggestionFailure.OUT_OF_CONTRACT));
      };
    }

    /**
     * WHY: a parte com dado inexistente não é guardada, e o conjunto sem ela
     * fica fora do contrato. Para a pessoa, o motivo é o dado que não existe.
     */
    private SuggestionOutcome refusedBy(SuggestionFailure refusal) {
      boolean leftNothing = refusal == SuggestionFailure.OUT_OF_CONTRACT
          && uncorrected != null;
      return leftNothing || refusal == SuggestionFailure.UNKNOWN_DATA
          ? new SuggestionOutcome.Failed(SuggestionFailure.UNKNOWN_DATA,
              uncorrected)
          : new SuggestionOutcome.Failed(refusal);
    }

    private Uni<Boolean> checking() {
      return progress.enter(attempted, SuggestionStage.CHECKING, null);
    }

    private Uni<SuggestionOutcome> review(LoopLimits used,
        LoopOutcome outcome) {
      return checking().flatMap(entered -> received()).flatMap(parts -> {
        ProposalVerdict verdict = attempted.reviewParts(parts, dialect);
        if (verdict.isAccepted()) {
          return permitted(
              new SuggestionOutcome.Accepted(verdict.proposal()));
        }
        return adjusted
            ? done(refusedBy(verdict.refusal()))
            : adjust(used, outcome, parts, verdict.refusal());
      });
    }

    private Uni<SuggestionOutcome> adjust(LoopLimits used, LoopOutcome outcome,
        List<SuggestionPart> parts, SuggestionFailure refusal) {
      LoopReport report = outcome.report();
      int turnsLeft = used.turns() - report.turns();
      if (turnsLeft < 1) {
        return done(
            new SuggestionOutcome.Failed(SuggestionFailure.ANSWER_TOO_LONG));
      }
      adjusted = true;
      LoopLimits left = new LoopLimits(turnsLeft,
          Math.max(0, used.reads() - report.reads()),
          Math.max(0, used.parts() - report.parts()),
          used.consecutiveRefusals(), used.readTimeout());
      List<PastTurn> history = outcome.history().isEmpty()
          ? List.of()
          : List.of(new PastTurn(outcome.history()));
      return loop(left, request(parts, refusal, history));
    }

    private Uni<SuggestionOutcome> gated(GateReason reason) {
      return reason == GateReason.STOP_REQUESTED
          ? stopped()
          : done(SuggestionOutcome.of(reason));
    }

    // WHY: parar não é erro. Sem parte ou sem mudança, não há o que aplicar; o
    // conjunto recusado falha sem gerar de novo, porque a pessoa parou.
    private Uni<SuggestionOutcome> stopped() {
      return received().flatMap(parts -> {
        return parts.isEmpty()
            ? done(new SuggestionOutcome.Cancelled())
            : checking().flatMap(entered -> kept(parts));
      });
    }

    private Uni<SuggestionOutcome> kept(List<SuggestionPart> parts) {
      ProposalVerdict verdict = attempted.reviewParts(parts, dialect);
      if (!verdict.isAccepted()) {
        return done(refusedBy(verdict.refusal()));
      }
      return verdict.proposal().operations().isEmpty()
          ? done(new SuggestionOutcome.Cancelled())
          : permitted(new SuggestionOutcome.Accepted(
              verdict.proposal().asPartial()));
    }

    private Uni<SuggestionOutcome> permitted(SuggestionOutcome accepted) {
      return new MemberCheck(permissions).denialFor(attempted)
          .map(denial -> denial.map(SuggestionOutcome::of)
              .orElse(accepted));
    }
  }

  private static SuggestionOutcome providerFailure(LoopReport report) {
    TurnStatus status = report.lastStatus();
    Duration retryAfter = report.retryAfter();
    return switch (status) {
      case REFUSED ->
        new SuggestionOutcome.Failed(SuggestionFailure.MODEL_REFUSED);
      case TRUNCATED ->
        new SuggestionOutcome.Failed(SuggestionFailure.ANSWER_TOO_LONG);
      case MISCONFIGURED ->
        new SuggestionOutcome.Failed(SuggestionFailure.PROVIDER_ERROR);
      case OUT_OF_SHAPE -> new SuggestionOutcome.Retryable(
          SuggestionFailure.OUT_OF_CONTRACT, retryAfter);
      case LIMITED -> new SuggestionOutcome.Retryable(
          SuggestionFailure.PROVIDER_LIMITED, retryAfter);
      case UNAVAILABLE -> new SuggestionOutcome.Retryable(
          SuggestionFailure.PROVIDER_UNAVAILABLE, retryAfter);
      case COMPLETED -> throw new IllegalStateException(
          "volta completa não encerra o laço pelo fornecedor");
    };
  }

  private static Uni<SuggestionOutcome> done(SuggestionOutcome outcome) {
    return Uni.createFrom().item(outcome);
  }
}
