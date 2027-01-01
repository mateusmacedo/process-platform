package dev.processplatform.inference;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.inference.domain.model.Admission;
import dev.processplatform.inference.domain.model.CallRecord;
import dev.processplatform.inference.domain.model.LoopEnd;
import dev.processplatform.inference.domain.model.LoopLimits;
import dev.processplatform.inference.domain.model.ToolCall;
import dev.processplatform.inference.domain.model.ToolDefinition;
import dev.processplatform.inference.domain.model.ToolExchange;
import dev.processplatform.inference.domain.model.ToolKind;
import dev.processplatform.inference.domain.model.ToolResult;
import dev.processplatform.inference.domain.port.out.TurnGate;
import io.smallrye.mutiny.Uni;

/**
 * As chamadas de ferramenta de uma execução: a conferência dos limites, o
 * atendimento e as contas delas. Cada resposta diz se o laço para.
 */
final class ToolAnswering {

  private static final String UNKNOWN_TOOL = "unknown_tool";
  private static final String INVALID_ARGUMENTS = "invalid_arguments";
  private static final String CALL_LIMIT_REACHED = "call_limit_reached";
  private static final String TIMED_OUT = "timed_out";
  private static final String NO_REASON = "";

  private final Map<String, RegisteredTool> tools;
  private final TurnGate gate;
  private final LoopLimits limits;
  private final List<CallRecord> calls = new ArrayList<>();
  private int reads;
  private int parts;
  private boolean answeredInTurn;
  private boolean refusedInTurn;
  private int refusedTurnsInARow;

  ToolAnswering(Map<String, RegisteredTool> tools, TurnGate gate,
      LoopLimits limits) {
    this.tools = tools;
    this.gate = gate;
    this.limits = limits;
  }

  int reads() {
    return reads;
  }

  int parts() {
    return parts;
  }

  List<CallRecord> calls() {
    return calls;
  }

  Uni<LoopRun.Stop> answer(ToolCall call, List<ToolExchange> exchanges) {
    RegisteredTool registered = tools.get(call.name());
    if (registered == null) {
      reads++;
      return answered(exchanges, call, CallRecord.UNKNOWN_TOOL,
          ToolResult.refused(UNKNOWN_TOOL));
    }
    ToolDefinition definition = registered.definition();
    boolean beyondLimit = countAndCheckLimit(definition.kind());
    if (definition.input().mismatch("", call.arguments()).isPresent()) {
      return answered(exchanges, call, definition.name(),
          ToolResult.refused(INVALID_ARGUMENTS));
    }
    if (beyondLimit) {
      return beyondLimit(exchanges, call, definition);
    }
    return gate.admitCall(call)
        .flatMap(admission -> admission.isAdmitted()
            ? run(exchanges, call, registered)
            : denied(call, admission));
  }

  private boolean countAndCheckLimit(ToolKind kind) {
    if (kind == ToolKind.READ) {
      reads++;
      return reads > limits.reads();
    }
    parts++;
    return parts > limits.parts();
  }

  private Uni<LoopRun.Stop> beyondLimit(List<ToolExchange> exchanges,
      ToolCall call, ToolDefinition definition) {
    if (definition.kind() == ToolKind.READ) {
      return answered(exchanges, call, definition.name(),
          ToolResult.refused(CALL_LIMIT_REACHED));
    }
    calls.add(new CallRecord(definition.name(), CALL_LIMIT_REACHED));
    return LoopRun.stop(new LoopRun.Stop(LoopEnd.PART_LIMIT, NO_REASON));
  }

  private Uni<LoopRun.Stop> denied(ToolCall call, Admission admission) {
    calls.add(new CallRecord(call.name(), admission.reason()));
    return LoopRun.stop(LoopRun.denial(admission));
  }

  // WHY: só a leitura tem prazo, porque recusar por demora uma gravação que
  // ainda pode acontecer faria o modelo pedir a mesma parte de novo.
  private Uni<LoopRun.Stop> run(List<ToolExchange> exchanges, ToolCall call,
      RegisteredTool registered) {
    ToolDefinition definition = registered.definition();
    Uni<ToolResult> result = registered.tool().call(call.arguments());
    if (definition.kind() == ToolKind.READ) {
      result = result.ifNoItem().after(limits.readTimeout())
          .recoverWithItem(() -> ToolResult.refused(TIMED_OUT));
    }
    return result
        .flatMap(found -> answered(exchanges, call, definition.name(), found));
  }

  private Uni<LoopRun.Stop> answered(List<ToolExchange> exchanges,
      ToolCall call, String toolName, ToolResult result) {
    exchanges.add(new ToolExchange(call, result));
    calls.add(new CallRecord(toolName,
        result.refused() ? result.refusalCode() : CallRecord.ANSWERED));
    noteInTurn(result);
    return LoopRun.carryOn();
  }

  private void noteInTurn(ToolResult result) {
    if (!result.refused()) {
      answeredInTurn = true;
    } else if (!CALL_LIMIT_REACHED.equals(result.refusalCode())) {
      refusedInTurn = true;
    }
  }

  /**
   * Fecha a volta e diz se as recusas encerram o laço.
   *
   * <p>
   * WHY: o modelo só lê as recusas na volta seguinte. Contar cada chamada
   * encerraria quem repete o mesmo engano numa resposta só, sem a chance de
   * corrigir.
   */
  boolean endsOnRefusalsAfterTurn() {
    if (answeredInTurn) {
      refusedTurnsInARow = 0;
    } else if (refusedInTurn) {
      refusedTurnsInARow++;
    }
    answeredInTurn = false;
    refusedInTurn = false;
    return refusedTurnsInARow >= limits.consecutiveRefusals();
  }
}
