package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * As partes entregues e a proposta que elas formam: a revisada sai, e a revisão
 * entra no lugar dela.
 */
final class SuggestedParts {

  private static final Explanation NOTHING_TO_EXPLAIN = new Explanation("",
      List.of(), List.of(), new FieldSuggestion("", ""));

  private final List<SuggestionPart> parts;

  SuggestedParts(List<SuggestionPart> parts) {
    this.parts = List.copyOf(parts);
  }

  Proposal assembled() {
    List<SuggestionPart> standing = standing();
    Explanation explanation = contents(standing, SuggestionPart::explanation)
        .reduce(NOTHING_TO_EXPLAIN, (earlier, later) -> later);
    return new Proposal(contents(standing, SuggestionPart::operation).toList(),
        contents(standing, SuggestionPart::question).toList(),
        contents(standing, SuggestionPart::example).toList(), explanation);
  }

  /** A forma, o trecho citado e, na revisão, o que ela substitui e por quê. */
  Optional<SuggestionFailure> refusalOf(SuggestionPart candidate,
      SuggestionMaterial material) {
    if (!hasTheContentOfItsKind(candidate)) {
      return Optional.of(SuggestionFailure.OUT_OF_CONTRACT);
    }
    if (!quotesThePerson(candidate.sourceExcerpt(), material)) {
      return Optional.of(SuggestionFailure.UNKNOWN_SOURCE);
    }
    if (candidate.kind() != PartKind.REVISION) {
      return Optional.empty();
    }
    if (parts.stream().noneMatch(part -> part.seq() == candidate.replaces())) {
      return Optional.of(SuggestionFailure.UNKNOWN_REFERENCE);
    }
    return candidate.reason().isBlank()
        ? Optional.of(SuggestionFailure.OUT_OF_CONTRACT)
        : Optional.empty();
  }

  /** Alguma parte que vale cita um trecho, já conferido na entrada dela. */
  boolean quotesSomething() {
    return standing().stream()
        .anyMatch(part -> !part.sourceExcerpt().isBlank());
  }

  int nextSeq() {
    return parts.stream().mapToInt(SuggestionPart::seq).max().orElse(0) + 1;
  }

  SuggestedParts with(SuggestionPart candidate) {
    List<SuggestionPart> extended = new ArrayList<>(parts);
    extended.add(candidate.numbered(nextSeq()));
    return new SuggestedParts(extended);
  }

  /**
   * A última parte com o conteúdo de {@code checked}, a proposta que este
   * conjunto monta depois de conferida.
   */
  SuggestionPart newestIn(Proposal checked) {
    SuggestionPart newest = parts.getLast();
    return newest.withContents(
        newest.operation() == null
            ? null
            : lastOfItsType(newest.operation(), checked),
        newest.example() == null ? null : checked.examples().getLast());
  }

  /**
   * WHY: a proposta agrupa as operações por tipo, sem trocar a ordem dentro de
   * cada um; a que chegou por último é a última do tipo dela, e não da lista.
   */
  private static ProposedOperation lastOfItsType(ProposedOperation newest,
      Proposal checked) {
    return checked.operations().stream()
        .filter(operation -> operation.type() == newest.type()).toList()
        .getLast();
  }

  private List<SuggestionPart> standing() {
    Set<Integer> replaced = new HashSet<>();
    for (SuggestionPart part : parts) {
      if (part.kind() == PartKind.REVISION) {
        replaced.add(part.replaces());
      }
    }
    return parts.stream().filter(part -> !replaced.contains(part.seq()))
        .toList();
  }

  private static <T> Stream<T> contents(List<SuggestionPart> standing,
      Function<SuggestionPart, T> content) {
    return standing.stream().map(content).filter(Objects::nonNull);
  }

  private static boolean hasTheContentOfItsKind(SuggestionPart part) {
    return switch (part.kind()) {
      case UNDERSTANDING -> !part.understanding().isBlank();
      case OPERATION -> part.operation() != null;
      case QUESTION -> part.question() != null;
      case EXAMPLE -> part.example() != null;
      case EXPLANATION -> part.explanation() != null;
      case REVISION -> part.operation() != null || part.question() != null
          || part.example() != null || part.explanation() != null
          || !part.understanding().isBlank();
    };
  }

  private static boolean quotesThePerson(String excerpt,
      SuggestionMaterial material) {
    return excerpt.isEmpty() || material.text().contains(excerpt)
        || material.answers().stream()
            .anyMatch(given -> given.answer().contains(excerpt))
        || material.sources().stream()
            .anyMatch(source -> source.text().contains(excerpt));
  }
}
