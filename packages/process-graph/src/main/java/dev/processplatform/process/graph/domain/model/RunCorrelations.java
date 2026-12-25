package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * As chaves de correlação na execução: a primeira mensagem enviada ou recebida
 * que leva uma chave a preenche, e as seguintes precisam ter o mesmo valor. A
 * chave com assinatura não aprende com a mensagem: o valor dela vem dos dados
 * do processo ({@link RunContextKeys}, ADR 0057).
 *
 * <p>
 * NOTE: cada valor entra no estado por {@link RunFlow#keepKey}, com o dono, e
 * cada critério de uma espera sai de {@link #criteriaOf}.
 */
final class RunCorrelations {

  static final String NOT_EVALUATED = "correlation-not-evaluated";
  static final String MISMATCH = "correlation-mismatch";

  private static final String WITHOUT_VALUE = "Chave de correlação sem valor.";
  private static final String DIVERGED = "Chave de correlação divergente.";

  private RunCorrelations() {
  }

  /**
   * O que vale num lugar do desenho: os termos das mensagens, as chaves que o
   * processo calcula pelos dados dele e o dono dos valores.
   */
  private record Reach(List<RunMessageTerms> terms,
      List<RunKeySubscription> subscriptions, RunKeyOwner owner) {

    RunMessageTerms of(String message) {
      for (RunMessageTerms declared : terms) {
        if (declared.message().equals(message)) {
          return declared;
        }
      }
      return new RunMessageTerms(message, null, List.of());
    }

    boolean computes(RunCorrelationKey key) {
      return subscriptions.stream()
          .anyMatch(subscription -> subscription.key().equals(key.id()));
    }
  }

  /**
   * O subprocesso desenhado no processo usa as definições dele e divide as
   * chaves; a versão chamada, que a simulação percorre por dentro, tem as
   * próprias.
   */
  private static Reach reachOf(RunLevel plan, String scope) {
    String current = scope;
    while (current != null) {
      RunPlace owner = RunPlace.locate(plan, current);
      RunLevel inner = owner == null ? null : owner.step().inner();
      if (inner != null && inner.messageTerms() != null) {
        return new Reach(inner.messageTerms(), inner.keySubscriptions(),
            RunKeyOwner.calledAt(current));
      }
      current = RunRefs.scopeOf(current);
    }
    List<RunMessageTerms> terms = plan.messageTerms();
    return new Reach(terms == null ? List.of() : terms,
        plan.keySubscriptions(), RunKeyOwner.RUN);
  }

  /** O prazo da mensagem enviada no escopo, ou {@code null} sem um. */
  static String retentionOf(RunLevel plan, String scope, String message) {
    return reachOf(plan, scope).of(message).retention();
  }

  /** O que a espera pela mensagem, no escopo, exige das chaves dela. */
  static List<RunKeyCriterion> criteriaOf(RunLevel plan,
      List<RunKeyValue> values, String scope, String message) {
    return criteriaOf(reachOf(plan, scope), values, message);
  }

  private static List<RunKeyCriterion> criteriaOf(Reach reach,
      List<RunKeyValue> values, String message) {
    List<RunKeyCriterion> criteria = new ArrayList<>();
    for (RunCorrelationKey key : reach.of(message).keys()) {
      RunKeyValue known = null;
      for (RunKeyValue value : values) {
        if (value.isOf(reach.owner(), key.id())) {
          known = value;
        }
      }
      criteria.add(reach.computes(key)
          ? RunKeyCriterion.ofContext(key, known)
          : RunKeyCriterion.of(key, known));
    }
    return criteria;
  }

  /**
   * Por que a mensagem endereçada à ativação não pode ser recebida, ou
   * {@code null} quando pode.
   *
   * <p>
   * NOTE: a chave da instância que ficou sem valor não recusa a mensagem
   * endereçada: quem a endereçou já disse de quem ela é.
   */
  static RunRefusal refusalOf(RunTarget target,
      RunEvent.MessageReceived event) {
    MessageCorrelation.Match match = MessageCorrelation.match(event.values(),
        criteriaOf(target.plan(), target.state().keys(),
            target.place().scope(), event.message()),
        target.expressions());
    return switch (match.result()) {
      case KEY_NOT_EXTRACTED -> RunRefusal
          .correlationNotExtracted(match.properties());
      case UNMATCHED, MISMATCHED -> RunRefusal
          .correlationMismatch(match.keys());
      default -> null;
    };
  }

  /**
   * Aprende com a mensagem o valor das chaves que a instância ainda não tem.
   * Na que a execução envia, a chave que não pôde ser calculada fica sem valor
   * e a que diverge guarda o que tinha, e as duas viram problema da etapa: a
   * mensagem já saiu.
   *
   * <p>
   * NOTE: a chave que vem dos dados do processo é recalculada antes, porque os
   * dados podem ter mudado neste mesmo passo, e a mensagem só é conferida com
   * ela. Depois de receber, a diferença não é um problema: a própria mensagem
   * pode ter mudado os dados.
   */
  static void learn(RunFlow flow, RunPlace place, String message,
      Map<String, Object> payload, RunEffect.KeyOrigin origin) {
    RunContextKeys.refresh(flow);
    boolean sent = origin == RunEffect.KeyOrigin.SENT;
    Reach reach = reachOf(flow.plan(), place.scope());
    Set<String> failed = new LinkedHashSet<>();
    List<String> diverged = new ArrayList<>();
    for (RunKeyCriterion criterion : criteriaOf(reach, flow.keys(),
        message)) {
      RunCorrelationKey key = criterion.key();
      RunKeyExtraction extracted = RunKeyExtraction.of(key, payload,
          flow.expressions());
      boolean learns = !criterion.hasValue() && !reach.computes(key);
      failed.addAll(extracted.failed());
      if (!extracted.complete()) {
        if (learns) {
          flow.keepKey(RunKeyValue.withoutValue(reach.owner(), key.id(),
              extracted.failed()));
        }
      } else if (learns) {
        flow.keepKey(RunKeyValue.filled(reach.owner(), key.id(),
            extracted.values()));
        flow.addEffect(new RunEffect.CorrelationUpdated(place.ref(),
            place.step().name(), message, reach.owner(), key.id(), key.name(),
            origin));
      } else if (sent && criterion.hasValue()
          && !extracted.values().equals(criterion.values())) {
        diverged.add(key.name());
      }
    }
    announceWithoutValue(flow, place, message, List.copyOf(failed));
    announceDiverged(flow, place, message, diverged);
  }

  private static void announceDiverged(RunFlow flow, RunPlace place,
      String message, List<String> keys) {
    if (keys.isEmpty()) {
      return;
    }
    flow.addEffect(new RunEffect.CorrelationMismatched(place.ref(),
        place.step().name(), message, keys));
    RunRules.notice(flow, place, MISMATCH, DIVERGED,
        List.of("A mensagem " + message + " leva outro valor em: "
            + String.join(", ", keys) + "."));
  }

  private static void announceWithoutValue(RunFlow flow, RunPlace place,
      String message, List<String> properties) {
    if (properties.isEmpty()) {
      return;
    }
    flow.addEffect(new RunEffect.CorrelationNotEvaluated(place.ref(),
        place.step().name(), message, properties));
    RunRules.notice(flow, place, NOT_EVALUATED, WITHOUT_VALUE,
        List.of("A mensagem " + message + " não traz um valor que sirva em: "
            + String.join(", ", properties) + "."));
  }

  /**
   * As esperas que seguem abertas, mas perderam o valor de uma chave calculada
   * pelos dados do processo, porque eles mudaram.
   */
  static List<RunMessageWait> withLostKeys(List<RunMessageWait> before,
      List<RunMessageWait> current) {
    List<RunMessageWait> lost = new ArrayList<>();
    for (RunMessageWait wait : current) {
      boolean lostOne = before.stream().filter(wait::isSameWaitAs)
          .anyMatch(earlier -> lostKeyOf(earlier, wait));
      if (lostOne) {
        lost.add(wait);
      }
    }
    return lost;
  }

  private static boolean lostKeyOf(RunMessageWait before,
      RunMessageWait after) {
    Set<String> computed = keysBoundBy(before,
        RunKeyCriterion.Binding.CONTEXT);
    Set<String> withoutValue = keysBoundBy(after,
        RunKeyCriterion.Binding.WITHOUT_VALUE);
    return !Collections.disjoint(computed, withoutValue);
  }

  private static Set<String> keysBoundBy(RunMessageWait wait,
      RunKeyCriterion.Binding binding) {
    return wait.keys().stream()
        .filter(criterion -> criterion.binding() == binding)
        .map(criterion -> criterion.key().id()).collect(Collectors.toSet());
  }

  /**
   * A espera que abre com uma chave sem valor, ou que a perde, não recebe a
   * mensagem publicada pelo nome: o problema fica na etapa, uma vez por
   * mensagem, para uma pessoa poder entregá-la à ativação.
   */
  static void announceOpened(RunFlow flow, List<RunMessageWait> opened) {
    Map<List<String>, Set<String>> found = new LinkedHashMap<>();
    for (RunMessageWait wait : opened) {
      Set<String> names = found.computeIfAbsent(
          List.of(wait.step(), wait.message()), key -> new LinkedHashSet<>());
      wait.keys().forEach(criterion -> names.addAll(criterion.failed()));
    }
    found.forEach((where, names) -> {
      if (!names.isEmpty()) {
        RunPlace place = RunPlace.locate(flow.plan(), where.getFirst());
        flow.addEffect(new RunEffect.CorrelationNotEvaluated(place.ref(),
            place.step().name(), where.getLast(), List.copyOf(names)));
        RunRules.notice(flow, place, NOT_EVALUATED, WITHOUT_VALUE,
            List.of("A espera pela mensagem " + where.getLast()
                + " só recebe a que for endereçada a ela; falta o valor de: "
                + String.join(", ", names) + "."));
      }
    });
  }
}
