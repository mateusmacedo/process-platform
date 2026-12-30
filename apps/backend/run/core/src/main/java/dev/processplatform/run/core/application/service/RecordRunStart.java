package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Intervention;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.port.out.ExecutionEngine;
import dev.processplatform.run.core.domain.port.out.ProcessVersions;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Registra o início que o {@code board} pediu ({@code run.start-requested.v1})
 * e inicia o workflow pelo id reservado (ADR 0040): confere a versão
 * publicada no {@code process}, grava a execução e chama o motor.
 *
 * <p>
 * NOTE: a reentrega encontra a execução gravada e só chama o início do motor
 * de novo, que não cria outro workflow; assim, a entrega que gravou e falhou
 * antes do motor se completa. Sem a versão publicada, a execução nasce
 * encerrada com falha e não vai ao motor. O motor recebe o Início do pedido em
 * cada entrega, porque a execução gravada não o guarda. A chave do contexto é o
 * {@code eventId} do pedido, e o autor é quem moveu o cartão ou iniciou à mão,
 * ou o sistema, no início por evento.
 * A execução que espera o cancelamento não começa: o pedido de cancelamento
 * segue para o motor ou, se o motor não a conhece, a fecha
 * ({@link Cancellations}).
 */
public final class RecordRunStart {

  static final String OPENING_SUFFIX = "/opening";

  public record Command(StartRequest request, CommandContext context) {

    public Command {
      Objects.requireNonNull(request, "request");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final ProcessVersions versions;
  private final ExecutionEngine engine;
  private final Clock clock;
  private final DeletedWorkspaces deletedWorkspaces;

  public RecordRunStart(Runs runs, ProcessVersions versions,
      ExecutionEngine engine, Clock clock) {
    this(runs, versions, engine, clock,
        DeletedWorkspaces.none());
  }

  public RecordRunStart(Runs runs, ProcessVersions versions,
      ExecutionEngine engine, Clock clock,
      DeletedWorkspaces deletedWorkspaces) {
    this.deletedWorkspaces = Objects.requireNonNull(deletedWorkspaces,
        "deletedWorkspaces");
    this.runs = Objects.requireNonNull(runs, "runs");
    this.versions = Objects.requireNonNull(versions, "versions");
    this.engine = Objects.requireNonNull(engine, "engine");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<ProcessRun> execute(Command command) {
    Objects.requireNonNull(command, "command");
    StartRequest request = command.request();
    return runs.find(request.workspace(), request.run())
        .flatMap(found -> foundOrRecorded(found, command))
        .call(run -> started(run, command));
  }

  private Uni<ProcessRun> foundOrRecorded(ProcessRun found, Command command) {
    if (found != null) {
      return Uni.createFrom().item(found);
    }
    StartRequest request = command.request();
    CommandContext context = command.context();
    Authorship by = new Authorship(request.workspace(), context.actor(),
        context.key(), clock.instant());
    return deletedWorkspaces.refuseDeleted(request.workspace())
        .chain(() -> versions.find(request.workspace(), request.process(),
            context.correlationId()))
        .map(version -> ProcessRun.start(request, Optional.ofNullable(version),
            by))
        .flatMap(start -> runs.create(request.workspace(), start, context))
        .onFailure(RunWrites::isConflict).recoverWithUni(
            () -> RunLookup.require(runs, request.workspace(), request.run()));
  }

  private Uni<Void> started(ProcessRun run, Command command) {
    CommandContext cause = command.context();
    if (run.isClosed()) {
      return Uni.createFrom().voidItem();
    }
    if (run.awaits(Intervention.Kind.CANCEL)) {
      return Cancellations.forward(runs, engine, clock, run, cause);
    }
    return engine.startAt(run, opening(cause), command.request().start());
  }

  /**
   * A causa do que o motor grava ao abrir a execução.
   *
   * <p>
   * WHY: a chave da mensagem já tem o recibo da criação. No início por evento o
   * autor dela também é o sistema, e com a mesma chave a primeira gravação do
   * motor seria recusada como outro pedido.
   */
  private static CommandContext opening(CommandContext request) {
    IdempotencyKey key = new IdempotencyKey(
        request.key().value() + OPENING_SUFFIX);
    return new CommandContext(request.actor(), key, request.requestHash(),
        request.correlationId(), request.chain());
  }
}
