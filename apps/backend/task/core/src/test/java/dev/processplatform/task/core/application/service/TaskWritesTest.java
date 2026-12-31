package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.ANA;
import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.TASK;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.assertFails;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.claimedBy;
import static dev.processplatform.task.core.TaskSamples.nextRevision;
import static dev.processplatform.task.core.TaskSamples.openTask;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.TaskError;
import dev.processplatform.task.core.TaskError.Code;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.CommandRequest;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.RunStatus;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskPermission;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import dev.processplatform.task.core.domain.model.WriteDispute;
import dev.processplatform.task.core.domain.model.WriteSubject;
import io.smallrye.mutiny.Uni;

/** Quando a repetição da gravação vira uma disputa contada, e de quê. */
class TaskWritesTest {

  private static final CommandContext EVENT = new CommandContext(
      Actor.system(), new IdempotencyKey("evt-1"), "hash-1", "corr-9");
  private static final WriteSubject SUBJECT = WriteSubject.ofTask(WORKSPACE,
      TASK, EVENT);

  private final List<WriteDispute> disputes = new ArrayList<>();
  private int attempts;

  /** A gravação que perde a disputa nas primeiras vezes e depois termina. */
  private Uni<String> losing(int times, Uni<String> last) {
    return TaskWrites.retrying(disputes::add, SUBJECT, () -> {
      attempts++;
      if (attempts <= times) {
        return Uni.createFrom().failure(TaskError.conflict("mudou"));
      }
      return last;
    });
  }

  private static Uni<String> accepted() {
    return Uni.createFrom().item("gravada");
  }

  @Test
  void countsNothingWhenTheFirstWriteIsAccepted() {
    assertEquals("gravada", await(losing(0, accepted())));

    assertEquals(List.of(), disputes);
  }

  @Test
  void countsOnceTheWriteAcceptedAfterRepeating() {
    assertEquals("gravada", await(losing(2, accepted())));

    assertEquals(List.of(new WriteDispute(SUBJECT, 3, false)), disputes);
  }

  @Test
  void countsTheLastAttemptAsGivingUp() {
    assertFails(Code.CONFLICT, losing(TaskWrites.ATTEMPTS, accepted()));

    assertEquals(
        List.of(new WriteDispute(SUBJECT, TaskWrites.ATTEMPTS, true)),
        disputes);
  }

  @Test
  void countsTheRepetitionThatEndedInAnotherRefusalWithoutGivingUp() {
    assertFails(Code.NOT_FOUND, losing(1,
        Uni.createFrom().failure(TaskError.notFound("saiu"))));

    assertEquals(List.of(new WriteDispute(SUBJECT, 2, false)), disputes);
  }

  @Test
  void aRequestThatReadAnOlderRevisionLosesTheDisputeOfItsTask() {
    InMemoryTasks tasks = new InMemoryTasks();
    FakeGrants grants = new FakeGrants();
    grants.allow(WORKSPACE, TaskPermission.COMPLETE);
    tasks.put(WORKSPACE, claimedBy(
        openTask(TaskAssignee.anyone(), Optional.empty()), ANA));
    tasks.interfere(() -> {
      tasks.interfere(() -> {
      });
      tasks.put(WORKSPACE, nextRevision(tasks.get(WORKSPACE, TASK)));
    });

    assertFails(Code.PRECONDITION_FAILED, new ReleaseTask(grants, tasks, CLOCK)
        .execute(new ReleaseTask.Command(new TaskTarget(WORKSPACE, TASK),
            Revision.unsaved(), new CommandRequest(new IdempotencyKey("k-1"),
                "hash-1", "corr-9"))));

    assertEquals(List.of(new WriteDispute(SUBJECT, 2, true)),
        tasks.disputes());
  }

  @Test
  void aMessageOfTheRunDisputesTheControlOfTheRun() {
    InMemoryTasks tasks = new ControlledMeanwhile();

    await(new BlockRunTasks(tasks, CLOCK)
        .execute(new BlockRunTasks.Command(WORKSPACE, RUN, 4, EVENT)));

    assertEquals(
        List.of(new WriteDispute(WriteSubject.ofRun(WORKSPACE, RUN, EVENT), 2,
            false)),
        tasks.disputes());
  }

  /** Outra mensagem grava o controle logo depois da primeira leitura dele. */
  private static final class ControlledMeanwhile extends InMemoryTasks {

    private boolean read;

    @Override
    public Uni<RunStatus> runStatus(WorkspaceId workspace, RunId run) {
      return super.runStatus(workspace, run).invoke(status -> {
        if (!read) {
          read = true;
          putRunStatus(workspace, new RunStatus(status.run(), status.pause(),
              status.closed(), status.closedVersion(),
              status.revision().next(), status.predecessor(),
              status.migratedTo()));
        }
      });
    }
  }
}
