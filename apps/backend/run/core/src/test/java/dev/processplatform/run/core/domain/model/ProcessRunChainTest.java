package dev.processplatform.run.core.domain.model;

import static dev.processplatform.run.core.RunSamples.BINDING;
import static dev.processplatform.run.core.RunSamples.BOARD;
import static dev.processplatform.run.core.RunSamples.BRUNO;
import static dev.processplatform.run.core.RunSamples.CARD;
import static dev.processplatform.run.core.RunSamples.PROCESS;
import static dev.processplatform.run.core.RunSamples.RUN;
import static dev.processplatform.run.core.RunSamples.VERSION;
import static dev.processplatform.run.core.RunSamples.WORKSPACE;
import static dev.processplatform.run.core.RunSamples.by;
import static dev.processplatform.run.core.RunSamples.startRequest;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class ProcessRunChainTest {

  private static final CausalChain CHAIN = CausalChain.of(1, "auto-1");

  @Test
  void startKeepsTheChainOfTheRequest() {
    StartRequest request = new StartRequest(WORKSPACE, RUN, CARD, BOARD,
        BINDING, PROCESS, List.of("approved"), Trigger.AUTOMATION,
        Optional.empty(), CHAIN);

    ProcessRun run = ProcessRun.start(request, Optional.of(VERSION),
        by(Actor.of(BRUNO), "start-1")).state();

    assertEquals(CHAIN, run.chain());
  }

  @Test
  void aRequestWithoutChainStartsAPersonRun() {
    ProcessRun run = ProcessRun.start(startRequest(), Optional.of(VERSION),
        by(Actor.of(BRUNO), "start-1")).state();

    assertEquals(CausalChain.person(), run.chain());
  }

  @Test
  void aRefusedStartKeepsTheChainWhileClosing() {
    StartRequest request = new StartRequest(WORKSPACE, RUN, CARD, BOARD,
        BINDING, PROCESS, List.of("approved"), Trigger.AUTOMATION,
        Optional.empty(), CHAIN);

    ProcessRun run = ProcessRun.start(request, Optional.empty(),
        by(Actor.of(BRUNO), "start-1")).state();

    assertEquals(Lifecycle.CLOSED, run.lifecycle());
    assertEquals(CHAIN, run.chain());
  }
}
