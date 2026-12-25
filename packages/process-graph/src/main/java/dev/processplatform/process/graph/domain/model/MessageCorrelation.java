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

    /** O que a espera exige vem dos dados do processo dela. */
    private boolean readsContext() {
      return keys.stream().anyMatch(criterion -> criterion
          .binding() == RunKeyCriterion.Binding.CONTEXT);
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

  /**
   * Quem recebe a mensagem, pelos dois mecanismos do BPMN, que não se excluem.
   * {@code byPredicate} são todas as esperas em que casa uma chave calculada
   * pelos dados do processo, com os nomes das chaves que casaram em
   * {@code predicateKeys}; {@code byKey} é a escolha entre as demais, de uma no
   * máximo.
   *
   * <p>
   * NOTE: sem ninguém por predicado, {@code byKey} olha todas as esperas e diz
   * por que ninguém recebe. Com alguém, ela só olha as que têm o mesmo valor, e
   * pode ser {@link CorrelationResult#AMBIGUOUS} sem impedir a entrega às
   * outras: quem entrega registra as duas coisas.
   */
  public record Recipients<T>(List<T> byPredicate, List<String> predicateKeys,
      Choice<T> byKey) {

    public Recipients {
      byPredicate = List.copyOf(byPredicate);
      predicateKeys = List.copyOf(predicateKeys);
      Objects.requireNonNull(byKey, "byKey");
    }

    /** Todas as esperas que recebem a mensagem, sem repetição. */
    public List<T> all() {
      Set<T> receiving = new LinkedHashSet<>(byPredicate);
      byKey.chosen().ifPresent(receiving::add);
      return List.copyOf(receiving);
    }

    /** No que deu a mensagem, considerados os dois mecanismos. */
    public CorrelationResult result() {
      return byPredicate.isEmpty()
          ? byKey.result()
          : CorrelationResult.MATCHED;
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
        case FILLED, CONTEXT -> same ? equal : different;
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
   * Escolhe, entre todas as esperas pelo nome, a única que recebe a mensagem,
   * com toda chave tratada como a de uma conversa; quem entrega também pelos
   * dados do processo usa {@link #recipients}.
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
      tried.add(attempt(payload, candidate, engine));
    }
    return choiceAmong(tried);
  }

  /**
   * Todas as esperas que recebem a mensagem, entre as que a esperam pelo nome.
   *
   * <p>
   * WHY: a chave comum diz de quem é a conversa, e por isso serve a uma
   * instância só; a chave calculada pelos dados do processo é um predicado, que
   * pode ser verdadeiro em várias (BPMN 2.0, 13.2.3). A que serve por estar
   * livre só entra quando ninguém tem o mesmo valor.
   */
  public static <T> Recipients<T> recipients(Map<String, Object> payload,
      List<Candidate<T>> candidates, ExpressionEngine engine) {
    List<Tried<T>> served = new ArrayList<>();
    List<Tried<T>> others = new ArrayList<>();
    for (Candidate<T> candidate : candidates) {
      Tried<T> one = attempt(payload, candidate, engine);
      if (candidate.readsContext()
          && one.match().result() == CorrelationResult.MATCHED) {
        served.add(one);
      } else {
        others.add(one);
      }
    }
    if (served.isEmpty()) {
      return new Recipients<>(List.of(), List.of(), choiceAmong(others));
    }
    List<Tried<T>> matched = with(others, CorrelationResult.MATCHED);
    Choice<T> byPredicate = choice(CorrelationResult.MATCHED, served);
    return new Recipients<>(distinct(byPredicate.targets()),
        byPredicate.keys(),
        matched.isEmpty()
            ? choice(CorrelationResult.UNMATCHED, List.of())
            : onlyOne(matched));
  }

  private static <T> Tried<T> attempt(Map<String, Object> payload,
      Candidate<T> candidate, ExpressionEngine engine) {
    return new Tried<>(candidate.target(),
        match(payload, candidate.keys(), engine));
  }

  private static <T> Choice<T> choiceAmong(List<Tried<T>> tried) {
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

  private static <E> List<E> distinct(List<E> items) {
    Set<E> seen = new LinkedHashSet<>(items);
    return List.copyOf(seen);
  }
}
