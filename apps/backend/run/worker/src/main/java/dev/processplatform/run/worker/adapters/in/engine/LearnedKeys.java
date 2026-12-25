package dev.processplatform.run.worker.adapters.in.engine;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.RunState;
import dev.processplatform.run.core.domain.model.AddressedMessage;

/**
 * As chaves de correlação que as mensagens aceitas vão preencher quando saírem
 * da fila do workflow.
 *
 * <p>
 * WHY: a mensagem aceita espera a vez na fila, e até lá o estado ainda mostra a
 * chave livre; sem isto, outra mensagem com outro valor seria aceita e só
 * depois recusada, quando quem a mandou já não pode guardá-la.
 */
final class LearnedKeys {

  private final Map<String, List<RunKeyValue>> queued = new LinkedHashMap<>();

  /** A mensagem entrou na fila; {@code after} são as chaves depois dela. */
  void queue(AddressedMessage message, List<RunKeyValue> after) {
    if (!after.isEmpty()) {
      queued.put(message.deliveryKey(), after);
    }
  }

  /** A mensagem saiu da fila: o que ela preencheu já está no estado. */
  void leave(AddressedMessage message) {
    queued.remove(message.deliveryKey());
  }

  /** O estado com as chaves que as mensagens da fila vão preencher. */
  RunState ahead(RunState state) {
    List<RunKeyValue> keys = new ArrayList<>(state.keys());
    for (List<RunKeyValue> after : queued.values()) {
      after.forEach(value -> fill(keys, value));
    }
    if (keys.equals(state.keys())) {
      return state;
    }
    return new RunState(state.status(), state.tokens(), state.nextToken(),
        state.takenExits(), state.data(), state.outcome(), state.milestone(),
        state.passes(), state.collections(), keys);
  }

  /** NOTE: o valor que a execução já tem não muda mais. */
  private static void fill(List<RunKeyValue> keys, RunKeyValue learned) {
    boolean known = learned.values().isEmpty() || keys.stream()
        .anyMatch(key -> isSameKey(key, learned) && !key.values().isEmpty());
    if (!known) {
      keys.removeIf(key -> isSameKey(key, learned));
      keys.add(learned);
    }
  }

  private static boolean isSameKey(RunKeyValue one, RunKeyValue other) {
    return one.owner().equals(other.owner()) && one.key().equals(other.key());
  }
}
