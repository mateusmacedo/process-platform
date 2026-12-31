package dev.processplatform.assistance.consumer.adapters.out.inference;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import dev.processplatform.assistance.core.domain.model.PartKind;
import dev.processplatform.assistance.core.domain.model.PartTool;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.inference.ScriptedCall;
import dev.processplatform.inference.ScriptedConversation;

class TestConversationsTest {

  @ParameterizedTest
  @EnumSource(SuggestionIntent.class)
  void keepsTheGeneralScriptOfEachIntentAfterTheSpecificOnes(
      SuggestionIntent intent) {
    List<Map<String, String>> ofTheIntent = TestConversations.all().stream()
        .map(ScriptedConversation::when)
        .filter(when -> intent.value().equals(when.get("intent"))).toList();

    assertEquals(Map.of("intent", intent.value()), ofTheIntent.getLast());
  }

  @ParameterizedTest
  @EnumSource(SuggestionIntent.class)
  void saysItIsATestAndAsksWithoutProposingAChange(SuggestionIntent intent) {
    List<SuggestionPart> parts = TestConversations.all().stream()
        .filter(script -> script.when()
            .equals(Map.of("intent", intent.value())))
        .flatMap(script -> script.turns().stream())
        .flatMap(turn -> turn.calls().stream())
        .map(call -> partOf(intent, call)).toList();

    assertEquals(List.of(PartKind.UNDERSTANDING, PartKind.QUESTION),
        parts.stream().map(SuggestionPart::kind).toList());
    assertEquals("Resposta de teste: sem fornecedor de IA.",
        parts.get(0).understanding());
  }

  private static SuggestionPart partOf(SuggestionIntent intent,
      ScriptedCall call) {
    return PartTool.offeredTo(intent).stream()
        .filter(tool -> tool.definition().name().equals(call.name()))
        .findFirst().orElseThrow().partOf(call.arguments());
  }
}
