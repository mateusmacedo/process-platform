package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * O casamento entre uma mensagem e quem a espera, pelas chaves de correlação
 * que cada processo declara (ADR 0057). O nome já casou: quem chama só traz as
 * esperas dele.
 *
 * <p>
 * NOTE: função pura, a mesma no interpretador e em quem entrega a mensagem. O
 * resultado traz nomes de chaves e de propriedades, para registrar, e nunca o
 * valor de uma delas.
 */
public final class MessageCorrelation {

  private MessageCorrelation() {
  }

  /**
   * O casamento com uma espera. {@code keys} são os nomes das chaves que o
   * decidiram, e {@code properties}, os das propriedades sem valor: na
   * mensagem, em {@link CorrelationResult#KEY_NOT_EXTRACTED}, ou na instância,
   * em {@link CorrelationResult#KEY_WITHOUT_VALUE}.
   */
  public record Match(CorrelationResult result, List<String> keys,
      List<String> properties) {

    public Match {
      Objects.requireNonNull(result, "result");
      keys = List.copyOf(keys);
      properties = List.copyOf(properties);
    }

    private static Match byKeys(CorrelationResult result, List<String> keys) {
      return new Match(result, keys, List.of());
    }
  }

  /** Uma espera candidata: quem é, para quem chama, e o que ela exige. */
  public record Candidate<T>(T target, List<RunKeyCriterion> keys) {

    public Candidate {
      Objects.requireNonNull(target, "target");
      keys = List.copyOf(keys);
    }
  }

  /**
   * A escolha entre as esperas: {@code targets} é a escolhida, quando
   * {@code result} entrega, ou as que o explicam nos demais, e a quantidade
   * delas é a contagem de candidatas da mensagem ambígua.
   */
  public record Choice<T>(CorrelationResult result, List<T> targets,
      List<String> keys, List<String> properties) {

    public Choice {
      Objects.requireNonNull(result, "result");
      targets = List.copyOf(targets);
      keys = List.copyOf(keys);
      properties = List.copyOf(properties);
    }

    /** A espera que recebe a mensagem, vazia quando ninguém a recebe. */
    public Optional<T> chosen() {
      return result.delivers()
          ? Optional.of(targets.getFirst())
          : Optional.empty();
    }
  }

  private record Tried<T>(T target, Match match) {
  }

  /**
   * Casa a carga com o que uma espera exige.
   *
   * <p>
   * NOTE: a chave que a mensagem não traz inteira barra a entrega mesmo com
   * outra que case, porque o processo declarou que ela a leva. A instância é
   * outra quando nenhuma chave preenchida casa, e o valor diverge quando uma
   * casa e outra, não.
   */
  public static Match match(Map<String, Object> payload,
      List<RunKeyCriterion> criteria, ExpressionEngine engine) {
    List<String> missing = new ArrayList<>();
    List<String> equal = new ArrayList<>();
    List<String> different = new ArrayList<>();
    List<String> withoutValue = new ArrayList<>();
    List<String> unknown = new ArrayList<>();
    List<String> open = new ArrayList<>();
    for (RunKeyCriterion criterion : criteria) {
      RunKeyExtraction extracted = RunKeyExtraction.of(criterion.key(),
          payload, engine);
      missing.addAll(extracted.failed());
      unknown.addAll(criterion.failed());
      boolean same = extracted.values().equals(criterion.values());
      List<String> names = switch (criterion.binding()) {
        case OPEN -> open;
        case WITHOUT_VALUE -> withoutValue;
        case FILLED -> same ? equal : different;
      };
      names.add(criterion.key().name());
    }
    if (criteria.isEmpty()) {
      return Match.byKeys(CorrelationResult.BY_NAME, List.of());
    }
    if (!missing.isEmpty()) {
      return new Match(CorrelationResult.KEY_NOT_EXTRACTED, List.of(),
          distinct(missing));
    }
    if (!different.isEmpty()) {
      return Match.byKeys(equal.isEmpty()
          ? CorrelationResult.UNMATCHED
          : CorrelationResult.MISMATCHED, different);
    }
    if (!equal.isEmpty()) {
      return Match.byKeys(CorrelationResult.MATCHED, equal);
    }
    return withoutValue.isEmpty()
        ? Match.byKeys(CorrelationResult.WILDCARD, open)
        : new Match(CorrelationResult.KEY_WITHOUT_VALUE, withoutValue,
            distinct(unknown));
  }

  /**
   * Escolhe, entre todas as esperas pelo nome, a que recebe a mensagem.
   *
   * <p>
   * NOTE: a chave preenchida que casa vence a que está livre. Sem nenhuma que
   * case, a espera cujo processo não acha a própria chave na mensagem, ou em
   * que uma chave diverge, impede a entrega a outra: a mensagem pode ser dela.
   */
  public static <T> Choice<T> choose(Map<String, Object> payload,
      List<Candidate<T>> candidates, ExpressionEngine engine) {
    List<Tried<T>> tried = new ArrayList<>();
    for (Candidate<T> candidate : candidates) {
      tried.add(new Tried<>(candidate.target(),
          match(payload, candidate.keys(), engine)));
    }
    List<Tried<T>> matched = with(tried, CorrelationResult.MATCHED);
    if (!matched.isEmpty()) {
      return onlyOne(matched);
    }
    for (CorrelationResult barrier : List.of(
        CorrelationResult.KEY_NOT_EXTRACTED, CorrelationResult.MISMATCHED)) {
      List<Tried<T>> barred = with(tried, barrier);
      if (!barred.isEmpty()) {
        return choice(barrier, barred);
      }
    }
    List<Tried<T>> loose = tried.stream()
        .filter(one -> one.match().result().isLoose()).toList();
    if (!loose.isEmpty()) {
      return onlyOne(loose);
    }
    List<Tried<T>> withoutValue = with(tried,
        CorrelationResult.KEY_WITHOUT_VALUE);
    return withoutValue.isEmpty()
        ? choice(CorrelationResult.UNMATCHED, List.of())
        : choice(CorrelationResult.KEY_WITHOUT_VALUE, withoutValue);
  }

  private static <T> List<Tried<T>> with(List<Tried<T>> tried,
      CorrelationResult result) {
    return tried.stream().filter(one -> one.match().result() == result)
        .toList();
  }

  private static <T> Choice<T> onlyOne(List<Tried<T>> serving) {
    return serving.size() == 1
        ? choice(serving.getFirst().match().result(), serving)
        : choice(CorrelationResult.AMBIGUOUS, serving);
  }

  private static <T> Choice<T> choice(CorrelationResult result,
      List<Tried<T>> tried) {
    List<T> targets = new ArrayList<>();
    List<String> keys = new ArrayList<>();
    List<String> properties = new ArrayList<>();
    for (Tried<T> one : tried) {
      targets.add(one.target());
      keys.addAll(one.match().keys());
      properties.addAll(one.match().properties());
    }
    return new Choice<>(result, targets, distinct(keys),
        distinct(properties));
  }

  private static List<String> distinct(List<String> names) {
    Set<String> seen = new LinkedHashSet<>(names);
    return List.copyOf(seen);
  }
}
