package dev.processplatform.process.adapters.in.rest;

/**
 * Os valores do {@code type} de cada variante do
 * {@link SimulationEffectResponse}, no JSON e no contrato.
 */
final class SimulationEffectTypes {

  static final String PROCESS_STARTED = "process-started";
  static final String STEP_OPENED = "step-opened";
  static final String STEP_RESOLVED = "step-resolved";
  static final String DECISION_TAKEN = "decision-taken";
  static final String DECISION_LEFT_TO_PERSON = "decision-left-to-person";
  static final String EXCEPTION_RAISED = "exception-raised";
  static final String SUBPROCESS_ENTERED = "subprocess-entered";
  static final String SUBPROCESS_FINISHED = "subprocess-finished";
  static final String MILESTONE_REACHED = "milestone-reached";
  static final String PATH_ENDED = "path-ended";
  static final String PROCESS_FINISHED = "process-finished";
  static final String NODE_PROBLEM = "node-problem";
  static final String LOOP_PASSED = "loop-passed";
  static final String ERROR_THROWN = "error-thrown";
  static final String ERROR_CAUGHT = "error-caught";
  static final String ERROR_UNRESOLVED = "error-unresolved";
  static final String ERROR_PROPAGATED = "error-propagated";
  static final String ESCALATION_THROWN = "escalation-thrown";
  static final String ESCALATION_CAUGHT = "escalation-caught";
  static final String ESCALATION_UNRESOLVED = "escalation-unresolved";
  static final String ESCALATION_PROPAGATED = "escalation-propagated";
  static final String SIGNAL_THROWN = "signal-thrown";
  static final String SIGNAL_CAUGHT = "signal-caught";
  static final String SUBSCRIPTION_OPENED = "subscription-opened";
  static final String SUBSCRIPTION_CLOSED = "subscription-closed";
  static final String CYCLE_STOPPED = "cycle-stopped";
  static final String MESSAGE_SENT = "message-sent";
  static final String MESSAGE_CAUGHT = "message-caught";
  static final String MESSAGE_MISMATCHED = "message-mismatched";
  static final String MESSAGE_WAIT_OPENED = "message-wait-opened";
  static final String MESSAGE_WAIT_CLOSED = "message-wait-closed";
  static final String CORRELATION_UPDATED = "correlation-updated";
  static final String CORRELATION_MISMATCHED = "correlation-mismatched";
  static final String CORRELATION_NOT_EVALUATED = "correlation-not-evaluated";
  static final String REPETITION_STARTED = "repetition-started";
  static final String REPETITION_ENDED = "repetition-ended";
  static final String REPETITION_PROBLEM = "repetition-problem";
  static final String REPETITION_STOPPED = "repetition-stopped";
  static final String BOUNDARY_TIMER_ARMED = "boundary-timer-armed";
  static final String BOUNDARY_TIMER_CARRIED = "boundary-timer-carried";
  static final String BOUNDARY_TRIGGERED = "boundary-triggered";
  static final String SCOPE_TERMINATED = "scope-terminated";
  static final String EVENT_RACE_DECIDED = "event-race-decided";

  private SimulationEffectTypes() {
  }
}
