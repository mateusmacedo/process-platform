package dev.processplatform.run.core.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.run.core.domain.model.MessageResult;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.MessageVerdict.Rejected;

/**
 * O que as esperas responderam a uma mesma mensagem, na ordem em que foram
 * escolhidas, e as falhas das que não puderam ser chamadas.
 */
record MessageAnswers(List<Given> given, List<Throwable> failures) {

  /** O que uma espera respondeu. */
  record Given(MessageTarget target, MessageVerdict verdict) {

    Given {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(verdict, "verdict");
    }
  }

  /** Uma chamada: a resposta da espera ou a falha técnica, uma das duas. */
  record Call(Optional<Given> answer, Optional<Throwable> failure) {

    static Call answered(MessageTarget target, MessageVerdict verdict) {
      return new Call(Optional.of(new Given(target, verdict)),
          Optional.empty());
    }

    static Call failed(Throwable cause) {
      return new Call(Optional.empty(), Optional.of(cause));
    }
  }

  MessageAnswers {
    given = List.copyOf(given);
    failures = List.copyOf(failures);
  }

  static MessageAnswers of(List<Call> calls) {
    return new MessageAnswers(
        calls.stream().map(Call::answer).flatMap(Optional::stream).toList(),
        calls.stream().map(Call::failure).flatMap(Optional::stream).toList());
  }

  /** As esperas que receberam a mensagem. */
  List<MessageTarget> accepted() {
    return given.stream()
        .filter(answer -> answer.verdict() instanceof MessageVerdict.Accepted)
        .map(Given::target).toList();
  }

  /** As que a recusaram, menos por um motivo de {@code holding}. */
  List<MessageTarget> refusedExceptFor(Set<Rejected.Reason> holding) {
    List<MessageTarget> refused = new ArrayList<>();
    for (Given answer : given) {
      if (answer.verdict() instanceof Rejected(var reason)
          && !holding.contains(reason)) {
        refused.add(answer.target());
      }
    }
    return refused;
  }

  /**
   * No que deu a mensagem entre todas: entregue, quando uma a recebeu, com o
   * aviso do campo fora da estrutura declarada; sem nenhuma, a recusa que pede
   * atenção antes da que só diz que ninguém espera.
   */
  MessageResult result() {
    List<MessageResult> results = given.stream().map(Given::verdict)
        .map(MessageResult::of).toList();
    if (results.contains(MessageResult.MISMATCHED)) {
      return MessageResult.MISMATCHED;
    }
    if (results.contains(MessageResult.DELIVERED)) {
      return MessageResult.DELIVERED;
    }
    return results.stream().filter(MessageResult::needsAttention).findFirst()
        .orElse(MessageResult.NOT_WAITING);
  }
}
