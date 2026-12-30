package dev.processplatform.assistance.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class PartRecordTest {

  @ParameterizedTest
  @MethodSource("oneOfEachKind")
  void readsBackThePartItRecorded(SuggestionPart part) {
    assertEquals(part, PartRecord.ofValues(PartRecord.toValues(part)));
  }

  static Stream<SuggestionPart> oneOfEachKind() {
    return Stream.of(
        new SuggestionPart(1, PartKind.UNDERSTANDING, null, null, "Compra",
            null, null, "compra", 0, ""),
        new SuggestionPart(2, PartKind.OPERATION, addStep("Triagem"), null,
            "", null, null, "", 0, ""),
        new SuggestionPart(3, PartKind.QUESTION, null,
            new OpenQuestion("Quem aprova?", List.of(), ""), "", null, null,
            "", 0, ""),
        new SuggestionPart(4, PartKind.REVISION, addStep("Análise"), null, "",
            null, null, "", 2, "o nome estava errado"),
        new SuggestionPart(5, PartKind.EXAMPLE, null, null, "",
            new ProposedExample(List.of(), "", false), null, "", 0, ""),
        new SuggestionPart(6, PartKind.EXPLANATION, null, null, "", null,
            new Explanation("Vai à diretoria.",
                List.of(new DesignReference(DesignReference.Kind.BRANCH,
                    "decisao", "alto")),
                List.of("Não considera o centro de custo."),
                new FieldSuggestion("valor", "900")),
            "", 0, ""));
  }

  private static ProposedOperation addStep(String label) {
    return Proposal.ofValues(new ProposalJson()
        .operation("addStep", "id", "s-1", "kind", "human-task", "label", label)
        .explained("Cria o bloco")).operations().get(0);
  }
}
