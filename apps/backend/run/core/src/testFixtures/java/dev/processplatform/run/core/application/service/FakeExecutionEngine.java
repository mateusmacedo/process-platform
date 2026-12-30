package dev.processplatform.run.core.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.StartPoint;
import dev.processplatform.run.core.domain.model.AdHocCommand;
import dev.processplatform.run.core.domain.model.AdHocVerdict;
import dev.processplatform.run.core.domain.model.CapacityExpiry;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.Decision;
import dev.processplatform.run.core.domain.model.DecisionVerdict;
import dev.processplatform.run.core.domain.model.EngineState;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.MilestoneResult;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.Resolution;
import dev.processplatform.run.core.domain.model.ResolutionVerdict;
import dev.processplatform.run.core.domain.model.Signal;
import dev.processplatform.run.core.domain.model.SignalVerdict;
import dev.processplatform.run.core.domain.port.out.ExecutionEngine;
import io.smallrye.mutiny.Uni;

/**
 * Anota cada chamada, na ordem, como {@code "<operação> <execução>"}, com o
 * que a identifica; aceita as decisões e descreve a execução em andamento até
 * o teste mandar outra resposta.
 */
public class FakeExecutionEngine implements ExecutionEngine {

  private final List<String> calls = new ArrayList<>();
  private final List<Resolution> resolutions = new ArrayList<>();
  private IdempotencyKey openingKey;
  private DecisionVerdict verdict = new DecisionVerdict.Accepted();
  private SignalVerdict signalVerdict = new SignalVerdict.Accepted();
  private AdHocVerdict adHocVerdict = new AdHocVerdict.Accepted();
  private ResolutionVerdict resolutionVerdict = new ResolutionVerdict.Accepted();
  private EngineState state = new EngineState.Running();
  private boolean knowsTheRun = true;

  public List<String> calls() {
    return List.copyOf(calls);
  }

  public List<Resolution> resolutions() {
    return List.copyOf(resolutions);
  }

  public void answer(DecisionVerdict next) {
    verdict = Objects.requireNonNull(next, "next");
  }

  public void answerSignals(SignalVerdict next) {
    signalVerdict = Objects.requireNonNull(next, "next");
  }

  public void answerAdHoc(AdHocVerdict next) {
    adHocVerdict = Objects.requireNonNull(next, "next");
  }

  public void answerResolutions(ResolutionVerdict next) {
    resolutionVerdict = Objects.requireNonNull(next, "next");
  }

  /** A chave com que o motor grava a abertura da última execução começada. */
  public IdempotencyKey openingKey() {
    return openingKey;
  }

  public void describeAs(EngineState next) {
    state = Objects.requireNonNull(next, "next");
  }

  /** O motor passa a não conhecer a execução, como se o início não chegasse. */
  public void forgetTheRun() {
    knowsTheRun = false;
  }

  @Override
  public Uni<Void> startAt(ProcessRun run, CommandContext cause,
      StartPoint start) {
    openingKey = cause.key();
    String at = start.node() == null ? "" : " at " + start.node();
    return called("start " + run.id().value() + " " + cause.key().value() + at);
  }

  @Override
  public Uni<Void> start(ProcessRun run, CommandContext cause,
      Optional<ResumeEntry> resume) {
    return called("start " + run.id().value() + " " + cause.key().value());
  }

  @Override
  public Uni<Boolean> cancel(ProcessRun run, CommandContext cause) {
    return called("cancel " + run.id().value()).replaceWith(knowsTheRun);
  }

  @Override
  public Uni<Void> terminate(ProcessRun run, String reason,
      CommandContext cause) {
    return called("terminate " + run.id().value());
  }

  @Override
  public Uni<Void> pause(ProcessRun run, CommandContext cause) {
    return called("pause " + run.id().value());
  }

  @Override
  public Uni<Void> resume(ProcessRun run, CommandContext cause) {
    return called("resume " + run.id().value());
  }

  private static String marked(List<String> uncheckedFields) {
    return uncheckedFields.isEmpty() ? "" : " " + uncheckedFields;
  }

  @Override
  public Uni<DecisionVerdict> deliver(ProcessRun run, Decision decision,
      IdempotencyKey delivery) {
    return called("deliver " + run.id().value() + " "
        + decision.task().value() + " " + delivery.value()
        + marked(decision.uncheckedFields()))
        .replaceWith(verdict);
  }

  @Override
  public Uni<Void> confirmMilestone(ProcessRun run, MilestoneResult result,
      CommandContext cause) {
    return called("milestone " + run.id().value() + " " + result.milestone()
        + " " + result.result().value() + " " + cause.key().value());
  }

  @Override
  public Uni<SignalVerdict> signal(ProcessRun run, Signal signal,
      IdempotencyKey delivery) {
    return called("signal " + run.id().value() + " "
        + signal.activation().value() + " " + signal.eventName() + " "
        + signal.id().value() + " " + delivery.value())
        .replaceWith(signalVerdict);
  }

  @Override
  public Uni<AdHocVerdict> adHoc(ProcessRun run, AdHocCommand command,
      IdempotencyKey delivery) {
    String asked = switch (command) {
      case AdHocCommand.Open open -> "open " + open.name();
      case AdHocCommand.Cancel cancel ->
        "cancel " + cancel.activation().value();
    };
    return called("ad-hoc " + run.id().value() + " " + asked + " "
        + command.requestId().value() + " " + delivery.value())
        .replaceWith(adHocVerdict);
  }

  @Override
  public Uni<ResolutionVerdict> resolve(ProcessRun run, Resolution resolution,
      IdempotencyKey delivery) {
    resolutions.add(resolution);
    return called("resolve " + run.id().value() + " "
        + resolution.incident().value() + " "
        + resolution.request().kind().value() + " " + delivery.value())
        .replaceWith(resolutionVerdict);
  }

  @Override
  public Uni<Void> expireCapacityWait(ProcessRun run, CapacityExpiry expiry,
      CommandContext cause) {
    return called("capacity-expired " + run.id().value() + " "
        + expiry.milestone() + " " + cause.key().value());
  }

  @Override
  public Uni<EngineState> describe(ProcessRun run) {
    return called("describe " + run.id().value()).replaceWith(state);
  }

  private Uni<Void> called(String call) {
    return Uni.createFrom().voidItem().invoke(() -> calls.add(call));
  }
}
