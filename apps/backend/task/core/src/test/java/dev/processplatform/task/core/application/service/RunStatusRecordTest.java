package dev.processplatform.task.core.application.service;

import static dev.processplatform.task.core.TaskSamples.CLOCK;
import static dev.processplatform.task.core.TaskSamples.RUN;
import static dev.processplatform.task.core.TaskSamples.WORKSPACE;
import static dev.processplatform.task.core.TaskSamples.await;
import static dev.processplatform.task.core.TaskSamples.context;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.Revision;
import dev.processplatform.task.core.domain.model.RunPause;
import dev.processplatform.task.core.domain.model.RunStatus;

/**
 * O registro do controle da execução que a pausa, a retomada e o encerramento
 * gravam, mesmo sem tarefa da execução, e que não volta atrás com a mensagem
 * repetida ou atrasada.
 */
class RunStatusRecordTest {

  private final InMemoryTasks tasks = new InMemoryTasks();
  private final BlockRunTasks blockRunTasks = new BlockRunTasks(tasks, CLOCK);
  private final ReleaseRunTasks releaseRunTasks = new ReleaseRunTasks(tasks,
      CLOCK);
  private final CloseRunTasks closeRunTasks = new CloseRunTasks(tasks, CLOCK);

  private static CommandContext event(String key) {
    return context(Actor.system(), key);
  }

  private void pause(long version, String key) {
    await(blockRunTasks.execute(
        new BlockRunTasks.Command(WORKSPACE, RUN, version, event(key))));
  }

  private void resume(long version, String key) {
    await(releaseRunTasks.execute(
        new ReleaseRunTasks.Command(WORKSPACE, RUN, version, event(key))));
  }

  private void close(long version, String key) {
    await(closeRunTasks.execute(
        new CloseRunTasks.Command(WORKSPACE, RUN, version, event(key))));
  }

  private RunStatus recorded() {
    return tasks.runStatusOf(WORKSPACE, RUN);
  }

  @Test
  void recordsThePauseOfARunThatHasNoTaskYet() {
    pause(9, "evt-paused");

    assertEquals(new RunStatus(RUN, new RunPause(true, 9), false, 0,
        new Revision(1)), recorded());
    assertEquals(0, tasks.writes());
  }

  @Test
  void aRepeatedOrLatePauseOrResumptionDoesNotMoveTheRecordBack() {
    pause(9, "evt-paused");

    resume(8, "evt-resumed-late");
    pause(9, "evt-paused");
    resume(9, "evt-resumed-same");

    assertEquals(new RunPause(true, 9), recorded().pause());
    assertEquals(1, tasks.statusWrites());
  }

  @Test
  void aRepeatedEndOrAControlAfterItDoesNotMoveTheRecordBack() {
    pause(9, "evt-paused");
    close(12, "evt-closed");

    close(12, "evt-closed");
    resume(13, "evt-resumed-after-end");

    assertEquals(new RunStatus(RUN, new RunPause(true, 9), true, 12,
        new Revision(2)), recorded());
    assertEquals(2, tasks.statusWrites());
  }
}
