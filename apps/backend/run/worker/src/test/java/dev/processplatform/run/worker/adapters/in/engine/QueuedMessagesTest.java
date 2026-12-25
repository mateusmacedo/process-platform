package dev.processplatform.run.worker.adapters.in.engine;

import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.ASKING;
import static dev.processplatform.process.graph.domain.model.SubscriptionGraphs.answering;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.graph.domain.model.InterpreterResult;
import dev.processplatform.process.graph.domain.model.RunGraphs;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunMessageWaits;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.run.core.domain.model.AddressedMessage;

/** O estado que as mensagens da fila vão deixar, visto pela seguinte. */
class QueuedMessagesTest {

  private static final int NUMBER = 7;
  private static final int OTHER = 8;
  private static final int LATEST = 9;

  private final RunInterpreter interpreter = new RunInterpreter();
  private final RunLevel plan = RunGraphs
      .plan(SubscribedRuns.correctable(SubscribedRuns.LATEST_NUMBER));
  private final RunState waiting = waitingForThePayment();
  private final String activation = RunMessageWaits.of(plan, waiting)
      .getFirst().token();
  private final QueuedMessages queued = new QueuedMessages();

  private RunState waitingForThePayment() {
    RunState started = accepted(interpreter.start(plan));
    return accepted(
        interpreter.apply(plan, started, answering(ASKING, NUMBER)));
  }

  private static RunState accepted(InterpreterResult result) {
    return assertInstanceOf(InterpreterResult.Accepted.class, result).state();
  }

  private RunState ahead() {
    return queued.ahead(plan, waiting, interpreter);
  }

  private AddressedMessage correction(String id, int number) {
    return SubscribedRuns.correction(id, activation, number);
  }

  private static Map<String, Object> keyOf(RunState state) {
    return state.keys().getFirst().values();
  }

  private static Map<String, Object> number(int value) {
    return Map.of("prop-numero", (double) value);
  }

  @Test
  void theStateIsTheOneOfNowWithoutMessagesInTheQueue() {
    assertSame(waiting, ahead());
  }

  @Test
  void theDataOfTheQueuedMessageGiveTheKeyItsNewValue() {
    queued.queue(correction("m-1", OTHER));

    assertEquals(number(NUMBER), keyOf(waiting));
    assertEquals(number(OTHER), keyOf(ahead()));
  }

  @Test
  void appliesTheMessagesInTheOrderTheyArrived() {
    queued.queue(correction("m-1", OTHER));
    queued.queue(correction("m-2", LATEST));

    assertEquals(number(LATEST), keyOf(ahead()));
  }

  @Test
  void theMessageThatLeftTheQueueNoLongerCounts() {
    queued.queue(correction("m-1", OTHER));
    queued.queue(correction("m-2", LATEST));

    queued.leave(correction("m-2", LATEST));

    assertEquals(number(OTHER), keyOf(ahead()));
  }

  @Test
  void theMessageTheRunIsGoingToRefuseChangesNothing() {
    queued.queue(SubscribedRuns.payment("m-1", activation, OTHER));

    assertSame(waiting, ahead());
  }

  @Test
  void theMessageForAWaitThatAnotherOneClosesChangesNothing() {
    queued.queue(SubscribedRuns.payment("m-1", activation, NUMBER));
    RunState paid = ahead();
    queued.queue(correction("m-2", OTHER));

    assertEquals(paid, ahead());
    assertEquals(number(NUMBER), keyOf(ahead()));
  }
}
