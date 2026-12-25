package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Um acontecimento que faz a execução avançar a partir de uma etapa parada
 * (ADR 0039). O que vale para a execução inteira tem entrada própria no
 * interpretador: o início ({@link Interpreter#start}), a retomada
 * ({@link Interpreter#resume}) e o sinal difundido
 * ({@link Interpreter#receive}).
 *
 * <p>
 * NOTE: {@code step} é o endereço da etapa ({@code <subprocesso>/<nó>});
 * {@code token} é o id da ficha que a resposta viu e pode faltar: sem ele,
 * vale a ficha mais antiga parada na etapa; com ele, a ficha precisa ainda
 * estar ali. {@code values} são os valores pelo id do campo: texto, número,
 * na caixa de marcação verdadeiro ou falso e, no campo de lista, a lista dos
 * itens. {@code note} pode faltar.
 */
public sealed interface RunEvent {

  String step();

  String token();

  /** Uma pessoa concluiu a etapa. */
  record Complete(String step, String token, Map<String, Object> values,
      String note) implements RunEvent {

    public Complete {
      Objects.requireNonNull(step, "step");
      values = copy(values);
    }
  }

  /** Uma pessoa escolheu por onde seguir, pelos ids das saídas. */
  record Choose(String step, String token, List<String> exits,
      Map<String, Object> values, String note) implements RunEvent {

    public Choose {
      Objects.requireNonNull(step, "step");
      exits = List.copyOf(exits);
      values = copy(values);
    }
  }

  /** Uma exceção presa à etapa foi acionada, pelo id do nó da exceção. */
  record Raise(String step, String token, String exception, String note)
      implements
        RunEvent {

    public Raise {
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(exception, "exception");
    }
  }

  /** A atividade (tarefa automatizada ou envio de mensagem) terminou. */
  record ActivityResult(String step, String token,
      Map<String, Object> values) implements RunEvent {

    public ActivityResult {
      Objects.requireNonNull(step, "step");
      values = copy(values);
    }
  }

  /**
   * A atividade falhou de vez: sem mais tentativas, ou registrada como falha
   * por uma pessoa. {@code code} é o {@code errorCode} do erro que a falha
   * vira, e {@code values}, o que o conector informou.
   */
  record ActivityFailed(String step, String token, String code,
      Map<String, Object> values) implements RunEvent {

    public ActivityFailed {
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(code, "code");
      values = copy(values);
    }
  }

  /**
   * Um prazo da etapa venceu: o do temporizador, o da espera por evento ou o
   * de uma exceção por tempo; {@code exception} escolhe a exceção e pode
   * faltar.
   */
  record DeadlineReached(String step, String token, String exception)
      implements
        RunEvent {

    public DeadlineReached {
      Objects.requireNonNull(step, "step");
    }
  }

  /**
   * Chegou a uma ativação a mensagem que ela esperava, com o nome e os valores
   * da carga. {@code message} falta ({@code null}) na resolução direta da
   * espera por evento que não refere mensagem (ADR 0043), e a ativação que
   * espera uma mensagem declarada só aceita a que traz o nome dela.
   */
  record MessageReceived(String step, String token, String message,
      Map<String, Object> values) implements RunEvent {

    public MessageReceived {
      Objects.requireNonNull(step, "step");
      values = copy(values);
    }

    /** A resolução direta da espera, sem nome nem carga. */
    public MessageReceived(String step, String token) {
      this(step, token, null, Map.of());
    }
  }

  /**
   * A etapa de uma pessoa reabre como ativação nova, com outra ficha, na
   * resolução de um incidente ou na reatribuição pelo vencimento (ADR 0043).
   */
  record Reopen(String step, String token) implements RunEvent {

    public Reopen {
      Objects.requireNonNull(step, "step");
    }
  }

  /**
   * A etapa de uma pessoa segue sem os valores, pela primeira saída ou pela
   * escolhida, na resolução de um incidente (ADR 0043).
   */
  record Skip(String step, String token, List<String> exits, String note)
      implements
        RunEvent {

    public Skip {
      Objects.requireNonNull(step, "step");
      exits = List.copyOf(exits);
    }
  }

  /**
   * A execução filha da etapa terminou (ADR 0043): {@code offered} é o que as
   * expressões dela leem, pela chave do bloco ({@code etapas.<chave>.<dado>}),
   * de onde saem as saídas declaradas no subprocesso. {@code error} é o erro
   * sem captura que a encerrou, ou {@code null} quando ela terminou sem erro.
   */
  record ChildFinished(String step, String token,
      Map<String, Map<String, Object>> offered, RunError error)
      implements
        RunEvent {

    public ChildFinished {
      Objects.requireNonNull(step, "step");
      offered = offered == null
          ? Map.of()
          : Collections.unmodifiableMap(new LinkedHashMap<>(offered));
    }

    /** A filha que terminou sem erro. */
    public ChildFinished(String step, String token,
        Map<String, Map<String, Object>> offered) {
      this(step, token, offered, null);
    }
  }

  /**
   * A execução filha da etapa lançou uma escalação que ela não captura (o
   * efeito {@link RunEffect.EscalationPropagated} dela). Vale enquanto a etapa
   * espera a filha: quem executa aplica na ordem dos lançamentos, antes do
   * {@link ChildFinished}.
   */
  record ChildEscalated(String step, String token, RunEscalation escalation)
      implements
        RunEvent {

    public ChildEscalated {
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(escalation, "escalation");
    }
  }

  /**
   * WHY: o valor nulo fica no mapa, porque é um valor recusado pelo campo, e
   * não um campo sem valor.
   */
  private static Map<String, Object> copy(Map<String, Object> values) {
    if (values == null) {
      return Map.of();
    }
    return Collections.unmodifiableMap(new LinkedHashMap<>(values));
  }

  /**
   * Um sinal lançado fora desta execução chegou, com o nome e os valores da
   * carga, respondido por uma ativação à escuta. É a resposta de uma etapa na
   * simulação, e a entrega vale para a execução inteira, pela mesma regra de
   * quem executa a versão ({@link Interpreter#receive}): a ativação só precisa
   * estar à escuta do sinal.
   */
  record SignalReceived(String step, String token, String signal,
      Map<String, Object> values) implements RunEvent {

    public SignalReceived {
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(signal, "signal");
      values = copy(values);
    }
  }
}
