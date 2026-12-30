package dev.processplatform.inference;

import static dev.processplatform.inference.LoopFakes.usage;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnStatus;
import dev.processplatform.inference.domain.port.out.TurnInference;

/** O modelo roteirizado no contrato da porta. */
class DeterministicTurnInferenceContractTest extends TurnInferenceContract {

  private static final long CEILING = 900;
  private static final Duration PAUSE = Duration.ofMillis(300);
  private static final InferenceUsage BILLED = usage(2, 20);

  @Override
  protected TurnInference calling(List<ScriptedCall> calls) {
    return model(turn(calls, TurnStatus.COMPLETED, BILLED, Duration.ZERO, ""));
  }

  @Override
  protected TurnInference ending(TurnStatus status) {
    InferenceUsage used = switch (status) {
      case LIMITED, UNAVAILABLE, MISCONFIGURED -> InferenceUsage.NONE;
      case COMPLETED, REFUSED, TRUNCATED, OUT_OF_SHAPE -> BILLED;
    };
    return model(turn(List.of(), status, used, Duration.ZERO, ""));
  }

  @Override
  protected TurnInference callingAfterReading(String expected,
      ScriptedCall call) {
    return model(
        turn(List.of(), TurnStatus.COMPLETED, BILLED, Duration.ZERO, ""),
        turn(List.of(call), TurnStatus.COMPLETED, BILLED, Duration.ZERO,
            expected));
  }

  @Override
  protected TurnInference pausingAfter(ScriptedCall call) {
    return model(
        turn(List.of(call), TurnStatus.COMPLETED, BILLED, PAUSE, ""));
  }

  private static ScriptedTurn turn(List<ScriptedCall> calls, TurnStatus status,
      InferenceUsage used, Duration pause, String afterReading) {
    return new ScriptedTurn(calls, status, used, pause, afterReading);
  }

  private static TurnInference model(ScriptedTurn... turns) {
    return new DeterministicTurnInference(
        List.of(new ScriptedConversation(Map.of("text", INPUT_TEXT),
            List.of(turns))),
        CEILING);
  }
}
