package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.GateReason;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.port.out.MemberPermissions;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.assistance.core.domain.port.out.SpendReservations;
import dev.processplatform.assistance.core.domain.port.out.SuggestionProgress;
import dev.processplatform.inference.domain.model.Admission;
import dev.processplatform.inference.domain.model.InferenceEvent;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.inference.domain.port.out.TurnGate;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * O controle de uma tentativa em volta de cada volta: chave, permissão,
 * reserva, posse e parada. Vale para uma tentativa só e numera as reservas
 * dela, porque a volta que a lib numera se repete quando o laço roda de novo.
 */
final class SuggestionTurnGate implements TurnGate {

  private final Suggestion attempted;
  private final SettingsStore settings;
  private final MemberCheck member;
  private final SpendReservations reservations;
  private final SuggestionProgress progress;
  private final AnswerLimits limits;
  private final Clock clock;
  private int reservation;
  private long reservedCeiling;
  private long overrunMicros;

  SuggestionTurnGate(Suggestion attempted, SettingsStore settings,
      MemberPermissions permissions, SpendReservations reservations,
      SuggestionProgress progress, AnswerLimits limits, Clock clock) {
    this.attempted = Objects.requireNonNull(attempted, "attempted");
    this.settings = Objects.requireNonNull(settings, "settings");
    this.member = new MemberCheck(permissions);
    this.reservations = Objects.requireNonNull(reservations, "reservations");
    this.progress = Objects.requireNonNull(progress, "progress");
    this.limits = Objects.requireNonNull(limits, "limits");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  @Override
  public Uni<Admission> admitTurn(TurnRequest request, int turn,
      long maxCostMicros) {
    return controlDenial()
        .flatMap(denial -> denial.isPresent()
            ? Uni.createFrom().item(denial)
            : settingsDenial())
        .flatMap(denial -> denial.isPresent()
            ? Uni.createFrom().item(denial)
            : member.denialFor(attempted))
        .flatMap(denial -> denial.isPresent()
            ? Uni.createFrom().item(denied(denial.get()))
            : reserve(request, maxCostMicros));
  }

  @Override
  public Uni<Admission> admitCall(ToolCall call) {
    return controlDenial()
        .flatMap(denial -> denial.isPresent()
            ? Uni.createFrom().item(denial)
            : member.denialFor(attempted))
        .map(denial -> denial.map(SuggestionTurnGate::denied)
            .orElseGet(Admission::admitted));
  }

  @Override
  public Uni<Void> turnEnded(int turn, InferenceEvent.TurnEnded ended) {
    long cost = ended.usage().costMicros();
    overrunMicros += Math.max(0, cost - reservedCeiling);
    return reservations.settle(attempted, reservation, cost, clock.instant());
  }

  /** Quanto o custo real passou do reservado, somado nas voltas. */
  long overrunMicros() {
    return overrunMicros;
  }

  // WHY: o prazo é comparado com o relógio injetado a cada consulta; um
  // temporizador com a duração restante ignoraria o relógio.
  @Override
  public Uni<Admission> interrupted() {
    return Multi.createFrom().ticks().every(limits.controlInterval())
        .onOverflow().drop()
        .onItem().transformToUniAndConcatenate(tick -> interruption())
        .select().where(Optional::isPresent)
        .toUni()
        .map(denial -> denied(denial.orElseThrow()));
  }

  private Uni<Optional<GateReason>> interruption() {
    if (isPastDeadline()) {
      return Uni.createFrom().item(Optional.of(GateReason.TIMED_OUT));
    }
    return controlDenial();
  }

  private boolean isPastDeadline() {
    return !clock.instant().isBefore(attempted.deadline());
  }

  private Uni<Optional<GateReason>> controlDenial() {
    return progress.control(attempted.workspace(), attempted.id())
        .map(control -> switch (control) {
          case RUNNING -> Optional.empty();
          case STOP_REQUESTED -> Optional.of(GateReason.STOP_REQUESTED);
          case ENDED -> Optional.of(GateReason.ENDED_ELSEWHERE);
        });
  }

  private Uni<Optional<GateReason>> settingsDenial() {
    return settings.of(attempted.workspace()).map(current -> {
      if (!current.covers(attempted.requestedAt())) {
        return Optional.of(GateReason.ASSISTANCE_DISABLED);
      }
      return isPastDeadline()
          ? Optional.of(GateReason.TIMED_OUT)
          : Optional.empty();
    });
  }

  private Uni<Admission> reserve(TurnRequest request, long maxCostMicros) {
    if (!limits.fitsContext(request)) {
      return Uni.createFrom().item(denied(GateReason.CONTEXT_TOO_LARGE));
    }
    Instant now = clock.instant();
    reservedCeiling = maxCostMicros;
    return progress.renew(attempted, limits.leaseEnd(now))
        .flatMap(renewed -> renewed.booleanValue()
            ? reserveCeiling(maxCostMicros, now)
            : Uni.createFrom().item(denied(GateReason.LEASE_LOST)));
  }

  private Uni<Admission> reserveCeiling(long maxCostMicros, Instant now) {
    return reservations
        .reserve(attempted, ++reservation, maxCostMicros, now)
        .map(fits -> fits.booleanValue()
            ? Admission.admitted()
            : denied(GateReason.SPEND_LIMIT_REACHED));
  }

  private static Admission denied(GateReason reason) {
    return Admission.denied(reason.value());
  }
}
