package dev.processplatform.run.worker.adapters.in.engine;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.InterpreterResult;
import dev.processplatform.process.graph.domain.model.RunEvent;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.run.core.domain.model.AddressedMessage;

/**
 * As mensagens aceitas que esperam a vez na fila do workflow.
 *
 * <p>
 * WHY: a mensagem aceita ainda não mudou o estado, e a seguinte precisa ser
 * conferida contra o que ela vai deixar: a espera fechada, a chave de
 * correlação preenchida e, na chave calculada pelos dados do processo, o valor
 * que os dados novos dão. Sem isto, a seguinte seria aceita e só depois
 * recusada, quando quem a mandou já não pode guardá-la, ou seria recusada pelo
 * valor antigo.
 *
 * <p>
 * NOTE: só as mensagens contam. A decisão, o sinal ou o resultado de atividade
 * que também espera na fila e muda o dado de uma chave é visto na hora de
 * aplicar a mensagem, e a recusa sai dali.
 */
final class QueuedMessages {

  private final Map<String, AddressedMessage> queued = new LinkedHashMap<>();

  void queue(AddressedMessage message) {
    queued.put(message.deliveryKey(), message);
  }

  /** A mensagem saiu da fila: o que ela muda passa a estar no estado. */
  void leave(AddressedMessage message) {
    queued.remove(message.deliveryKey());
  }

  /** O estado depois de todas elas, na ordem em que vão ser aplicadas. */
  RunState ahead(RunLevel plan, RunState state, RunInterpreter interpreter) {
    RunState ahead = state;
    for (AddressedMessage message : queued.values()) {
      ahead = after(message, plan, ahead, interpreter);
    }
    return ahead;
  }

  /** NOTE: a mensagem que a execução vai recusar não muda nada. */
  private static RunState after(AddressedMessage message, RunLevel plan,
      RunState state, RunInterpreter interpreter) {
    Optional<RunEvent> arrival = MessageExchange.arrivalOf(message, plan,
        state);
    if (arrival.isPresent() && interpreter.apply(plan, state,
        arrival.get()) instanceof InterpreterResult.Accepted accepted) {
      return accepted.state();
    }
    return state;
  }
}
