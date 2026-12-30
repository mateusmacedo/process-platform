package dev.processplatform.assistance.persistence;

import java.util.List;

import dev.processplatform.assistance.core.domain.model.ExampleValue;
import dev.processplatform.assistance.core.domain.model.Explanation;
import dev.processplatform.assistance.core.domain.model.FieldSuggestion;
import dev.processplatform.assistance.core.domain.model.OpenQuestion;
import dev.processplatform.assistance.core.domain.model.PartKind;
import dev.processplatform.assistance.core.domain.model.Proposal;
import dev.processplatform.assistance.core.domain.model.ProposalJson;
import dev.processplatform.assistance.core.domain.model.ProposedExample;
import dev.processplatform.assistance.core.domain.model.ProposedOperation;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;

/** Uma parte de cada tipo, com os campos que o tipo usa. */
final class SampleParts {

  private SampleParts() {
  }

  static List<SuggestionPart> oneOfEachKind() {
    return List.of(understanding(1), operation(2), question(3), revision(4),
        example(5), explanation(6, "A compra alta vai à diretoria."));
  }

  static SuggestionPart understanding(int seq) {
    return new SuggestionPart(seq, PartKind.UNDERSTANDING, null, null,
        "Compra com aprovação", null, null, "compra acima do limite", 0, "");
  }

  static SuggestionPart explanation(int seq, String text) {
    return new SuggestionPart(seq, PartKind.EXPLANATION, null, null, "", null,
        new Explanation(text, List.of(), List.of(),
            new FieldSuggestion("", "")),
        "", 0, "");
  }

  private static SuggestionPart operation(int seq) {
    return new SuggestionPart(seq, PartKind.OPERATION, addStep("Triagem"),
        null, "", null, null, "triagem", 0, "");
  }

  private static SuggestionPart question(int seq) {
    return new SuggestionPart(seq, PartKind.QUESTION, null,
        new OpenQuestion("Quem aprova?", List.of("Sim", "Não"), "decisao"), "",
        null, null, "", 0, "");
  }

  private static SuggestionPart revision(int seq) {
    return new SuggestionPart(seq, PartKind.REVISION, addStep("Análise"), null,
        "", null, null, "", 2, "o nome estava errado");
  }

  private static SuggestionPart example(int seq) {
    return new SuggestionPart(seq, PartKind.EXAMPLE, null, null, "",
        new ProposedExample(
            List.of(new ExampleValue("pedido", "valor", "900")), "alto", true),
        null, "", 0, "");
  }

  private static ProposedOperation addStep(String label) {
    return Proposal.ofValues(new ProposalJson()
        .operation("addStep", "id", "s-1", "kind", "human-task", "label", label)
        .explained("Cria o bloco")).operations().get(0);
  }
}
