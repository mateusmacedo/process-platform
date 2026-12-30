package dev.processplatform.board.consumer;

import java.time.Clock;

import dev.processplatform.board.core.application.service.InMemoryAutomations;
import dev.processplatform.board.core.application.service.InMemoryBoards;
import dev.processplatform.board.core.application.service.InMemoryWorkspaceClosures;
import dev.processplatform.board.core.application.service.ShutDownBoardWorkspace;
import dev.processplatform.board.core.application.service.WriteRecorder;

/**
 * Um {@link ShutDownBoardWorkspace} de verdade sobre um workspace sem quadros:
 * para os testes que não exercitam a exclusão, o resultado é o mesmo de um
 * workspace sem nada para desligar.
 */
public final class ShutDownStub {

  private ShutDownStub() {
  }

  public static ShutDownBoardWorkspace none() {
    WriteRecorder unrecorded = (workspace, context, effect, result, facts) -> {
    };
    return new ShutDownBoardWorkspace(new InMemoryWorkspaceClosures(),
        new InMemoryBoards(unrecorded), new InMemoryAutomations(unrecorded),
        Clock.systemUTC());
  }
}
