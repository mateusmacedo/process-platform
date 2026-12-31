package dev.processplatform.assistance.consumer.adapters.out.inference;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.inference.ScriptedCall;
import dev.processplatform.inference.ScriptedConversation;
import dev.processplatform.inference.ScriptedTurn;
import dev.processplatform.inference.domain.model.InferenceUsage;
import dev.processplatform.inference.domain.model.TurnStatus;

/**
 * Os roteiros do adaptador determinístico enquanto não há fornecedor. O caso de
 * referência tem os dele, o da descrição e os dos ajustes; o resto diz que a
 * resposta é de teste e faz uma pergunta, sem propor mudança.
 */
public final class TestConversations {

  private TestConversations() {
  }

  public static List<ScriptedConversation> all() {
    List<ScriptedConversation> conversations = new ArrayList<>(
        DescribeProcessScripts.all());
    conversations.addAll(AdjustmentScripts.all());
    for (SuggestionIntent intent : SuggestionIntent.values()) {
      conversations.add(new ScriptedConversation(
          Map.of("intent", intent.value()), List.of(onlyTurn())));
    }
    return conversations;
  }

  private static ScriptedTurn onlyTurn() {
    ScriptedCall understood = new ScriptedCall("declare_understanding",
        Map.of("understanding", "Resposta de teste: sem fornecedor de IA.",
            "sourceExcerpt", ""));
    ScriptedCall asked = new ScriptedCall("ask_question",
        Map.of("question", "O que você quer mudar no desenho?", "options",
            List.of(), "nodeId", ""));
    return new ScriptedTurn(List.of(understood, asked), TurnStatus.COMPLETED,
        new InferenceUsage("deterministic", 0, 0, 0), Duration.ZERO, "");
  }
}
