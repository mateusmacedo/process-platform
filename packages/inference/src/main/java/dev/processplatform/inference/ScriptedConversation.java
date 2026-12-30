package dev.processplatform.inference;

import java.util.List;
import java.util.Map;

/**
 * As voltas escritas para a entrada que tem os trechos pedidos.
 *
 * <p>
 * NOTE: {@code when} liga um caminho da entrada ({@code intent},
 * {@code selection.nodeId}, {@code answers.0.answer}) ao trecho que o texto
 * dele tem de conter, sem diferença de maiúsculas.
 */
public record ScriptedConversation(Map<String, String> when,
    List<ScriptedTurn> turns) {

  public ScriptedConversation {
    when = Map.copyOf(when);
    turns = List.copyOf(turns);
  }
}
