package dev.processplatform.assistance.core.domain.model;

import java.util.Objects;

/**
 * Um pedaço real da sugestão, conferido e gravado assim que chega.
 *
 * <p>
 * INVARIANT: {@code seq} cresce sem buraco por sugestão e continua entre
 * tentativas; zero é a parte que ainda não foi numerada.
 *
 * <p>
 * NOTE: só o campo do tipo da parte vem preenchido; os outros são nulos ou
 * vazios. {@code replaces} é o {@code seq} que a revisão troca, ou zero, e
 * {@code reason} é obrigatório nela.
 */
public record SuggestionPart(int seq, PartKind kind,
    ProposedOperation operation, OpenQuestion question, String understanding,
    ProposedExample example, Explanation explanation, String sourceExcerpt,
    int replaces, String reason) {

  public SuggestionPart {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(understanding, "understanding");
    Objects.requireNonNull(sourceExcerpt, "sourceExcerpt");
    Objects.requireNonNull(reason, "reason");
  }

  public SuggestionPart numbered(int number) {
    return new SuggestionPart(number, kind, operation, question,
        understanding, example, explanation, sourceExcerpt, replaces, reason);
  }

  /** A mesma parte com a operação e o exemplo já conferidos. */
  SuggestionPart withContents(ProposedOperation checkedOperation,
      ProposedExample checkedExample) {
    return new SuggestionPart(seq, kind, checkedOperation, question,
        understanding, checkedExample, explanation, sourceExcerpt, replaces,
        reason);
  }

  /** O mesmo conteúdo como revisão da parte {@code replaced}. */
  SuggestionPart revising(int replaced, String why) {
    return new SuggestionPart(seq, PartKind.REVISION, operation, question,
        understanding, example, explanation, sourceExcerpt, replaced, why);
  }
}
