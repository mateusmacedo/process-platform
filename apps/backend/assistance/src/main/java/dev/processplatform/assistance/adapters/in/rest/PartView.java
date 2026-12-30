package dev.processplatform.assistance.adapters.in.rest;

import dev.processplatform.assistance.core.domain.model.Explanation;
import dev.processplatform.assistance.core.domain.model.FieldSuggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.media.Schema;

/**
 * Uma parte entregue. O {@code content} tem a forma da proposta, com só a lista
 * do tipo da parte preenchida.
 *
 * @param replaces
 *          o número da parte trocada, só na revisão; zero nas demais
 * @param explained
 *          o {@code content.explanation} é desta parte
 */
public record PartView(int seq,
    @Schema(enumeration = {
        "understanding", "operation", "question", "revision",
        "example", "explanation"}) String kind,
    String understanding, String sourceExcerpt, int replaces, String reason,
    boolean explained, ContentView content) {

  public record ContentView(List<ProposalView.OperationView> operations,
      List<ProposalView.QuestionView> openQuestions,
      List<ProposalView.ExampleView> examples,
      ProposalView.ExplanationView explanation) {
  }

  private static final Explanation NOTHING = new Explanation("", List.of(),
      List.of(), new FieldSuggestion("", ""));

  static PartView of(SuggestionPart part) {
    return new PartView(part.seq(), part.kind().value(), part.understanding(),
        part.sourceExcerpt(), part.replaces(), part.reason(),
        part.explanation() != null, contentOf(part));
  }

  private static ContentView contentOf(SuggestionPart part) {
    return new ContentView(
        listOf(part.operation()).stream()
            .map(ProposalView.OperationView::of).toList(),
        listOf(part.question()).stream()
            .map(ProposalView.QuestionView::of).toList(),
        listOf(part.example()).stream()
            .map(ProposalView.ExampleView::of).toList(),
        ProposalView.ExplanationView.of(
            part.explanation() == null ? NOTHING : part.explanation()));
  }

  private static <T> List<T> listOf(T content) {
    return content == null ? List.of() : List.of(content);
  }
}
