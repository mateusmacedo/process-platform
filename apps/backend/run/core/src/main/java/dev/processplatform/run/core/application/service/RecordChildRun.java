package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.ChildStart;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.port.out.ProcessVersions;
import dev.processplatform.run.core.domain.port.out.Runs;
import io.smallrye.mutiny.Uni;

/**
 * Grava a execução filha que a etapa de subprocesso da mãe inicia
 * (ADR 0043), antes de o workflow filho começar: lê a mãe, de quem a filha
 * herda o cartão, o quadro e o vínculo, e o nome do processo chamado no
 * {@code process}.
 *
 * <p>
 * NOTE: chamado pela atividade do workflow da mãe. A atividade que roda de
 * novo encontra a filha gravada e não grava outra; a criação que perde a
 * disputa lê a gravada. A filha não passa pelo {@code board} nem manda
 * {@code run.start-requested.v1}.
 */
public final class RecordChildRun {

  public record Command(ChildStart start, CommandContext context) {

    public Command {
      Objects.requireNonNull(start, "start");
      Objects.requireNonNull(context, "context");
    }
  }

  private final Runs runs;
  private final ProcessVersions versions;
  private final Clock clock;
  private final DeletedWorkspaces deletedWorkspaces;

  public RecordChildRun(Runs runs, ProcessVersions versions, Clock clock) {
    this(runs, versions, clock,
        DeletedWorkspaces.none());
  }

  public RecordChildRun(Runs runs, ProcessVersions versions, Clock clock,
      DeletedWorkspaces deletedWorkspaces) {
    this.deletedWorkspaces = Objects.requireNonNull(deletedWorkspaces,
        "deletedWorkspaces");
    this.runs = Objects.requireNonNull(runs, "runs");
    this.versions = Objects.requireNonNull(versions, "versions");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<ProcessRun> execute(Command command) {
    Objects.requireNonNull(command, "command");
    ChildStart start = command.start();
    return runs.find(start.workspace(), start.run())
        .flatMap(found -> found != null
            ? Uni.createFrom().item(found)
            : recorded(command));
  }

  private Uni<ProcessRun> recorded(Command command) {
    ChildStart start = command.start();
    CommandContext context = command.context();
    Authorship by = new Authorship(start.workspace(), context.actor(),
        context.key(), clock.instant());
    return deletedWorkspaces.refuseDeleted(start.workspace())
        .chain(() -> RunLookup.require(runs, start.workspace(),
            start.parent().run()))
        .flatMap(mother -> versions
            .find(start.workspace(), start.process(), context.correlationId())
            .map(version -> ProcessRun.startChild(start, mother,
                Optional.ofNullable(version)
                    .map(PublishedVersion::processName),
                by)))
        .flatMap(creation -> runs.create(start.workspace(), creation,
            context))
        .onFailure(RunWrites::isConflict).recoverWithUni(
            () -> RunLookup.require(runs, start.workspace(), start.run()));
  }
}
