package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * As perguntas de um lote sem repetição: o mesmo valor, na mesma conferência, é
 * perguntado uma vez, e o veredito volta a cada campo ou célula que o espera
 * (ADR 0054).
 */
public final class DistinctChecks<Q extends PendingQuestion> {

  public static final int MAX_VALUES = 50;

  private record Asked(String connectionId, String path, String value) {

    static Asked of(PendingQuestion question) {
      return new Asked(question.check().connectionId(), question.check().path(),
          question.value());
    }
  }

  private final List<Q> pending;
  private final Map<Asked, Q> distinct = new LinkedHashMap<>();

  private DistinctChecks(List<Q> pending) {
    this.pending = List.copyOf(pending);
    this.pending.forEach(
        question -> distinct.putIfAbsent(Asked.of(question), question));
  }

  public static <Q extends PendingQuestion> DistinctChecks<Q> of(
      List<Q> pending) {
    return new DistinctChecks<>(pending);
  }

  public int size() {
    return distinct.size();
  }

  public boolean tooMany() {
    return size() > MAX_VALUES;
  }

  /** Uma pergunta por valor distinto, na ordem em que aparecem. */
  public List<Q> sent() {
    return List.copyOf(distinct.values());
  }

  /** Os vereditos de um lote que ficou sem resposta. */
  public List<FieldVerdict> unanswered() {
    return Collections.nCopies(size(), FieldVerdict.UNAVAILABLE);
  }

  /**
   * O veredito de cada campo ou célula, pelo endereço; {@code verdicts} vem na
   * ordem de {@link #sent()}.
   */
  public Map<String, FieldVerdict> byAddress(List<FieldVerdict> verdicts) {
    Map<Asked, FieldVerdict> answered = new HashMap<>();
    int position = 0;
    for (Asked asked : distinct.keySet()) {
      answered.put(asked, verdicts.get(position));
      position++;
    }
    Map<String, FieldVerdict> byAddress = new LinkedHashMap<>();
    pending.forEach(question -> byAddress.put(question.address(),
        answered.get(Asked.of(question))));
    return byAddress;
  }
}
