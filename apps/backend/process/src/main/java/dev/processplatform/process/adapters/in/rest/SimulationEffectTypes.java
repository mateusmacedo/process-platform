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

  private SimulationEffectTypes() {
  }
}
