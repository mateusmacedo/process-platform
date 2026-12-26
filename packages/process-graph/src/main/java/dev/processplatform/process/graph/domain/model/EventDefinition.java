package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * O que um evento lança ou captura, o {@code EventDefinition} do BPMN:
 * declarado no processo, para vários eventos referirem, ou contido no próprio
 * evento.
 *
 * <p>
 * NOTE: cada tipo do BPMN é um subtipo selado; por enquanto, o de erro, o de
 * escalação, o de sinal, o de mensagem, o de tempo e o de término.
 */
public sealed interface EventDefinition extends BaseElement {

  Type type();

  /** O tipo da definição, com o nome gravado no documento. */
  enum Type {
    ERROR("error"),
    ESCALATION("escalation"),
    SIGNAL("signal"),
    MESSAGE("message"),
    TIMER("timer"),
    TERMINATE("terminate");

    private final String value;

    Type(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }

    public static Optional<Type> fromValue(String value) {
      for (Type type : values()) {
        if (type.value.equals(value)) {
          return Optional.of(type);
        }
      }
      return Optional.empty();
    }
  }

  /**
   * O {@code ErrorEventDefinition}: sem {@code errorRef}, a captura pega
   * qualquer erro.
   */
  record ErrorDefinition(String id, String errorRef,
      List<Documentation> documentation,
      Map<String, Object> extensionElements) implements EventDefinition {

    public ErrorDefinition {
      Objects.requireNonNull(id, "id");
      documentation = List.copyOf(documentation);
      extensionElements = Extensions.copy(extensionElements);
    }

    public static ErrorDefinition of(String id, String errorRef) {
      return new ErrorDefinition(id, errorRef, List.of(), Map.of());
    }

    @Override
    public Type type() {
      return Type.ERROR;
    }
  }

  /**
   * O {@code EscalationEventDefinition}: sem {@code escalationRef}, a captura
   * pega qualquer escalação.
   */
  record EscalationDefinition(String id, String escalationRef,
      List<Documentation> documentation,
      Map<String, Object> extensionElements) implements EventDefinition {

    public EscalationDefinition {
      Objects.requireNonNull(id, "id");
      documentation = List.copyOf(documentation);
      extensionElements = Extensions.copy(extensionElements);
    }

    public static EscalationDefinition of(String id, String escalationRef) {
      return new EscalationDefinition(id, escalationRef, List.of(), Map.of());
    }

    @Override
    public Type type() {
      return Type.ESCALATION;
    }
  }

  /**
   * O {@code SignalEventDefinition}: sem {@code signalRef}, a captura pega
   * qualquer sinal.
   */
  record SignalDefinition(String id, String signalRef,
      List<Documentation> documentation,
      Map<String, Object> extensionElements) implements EventDefinition {

    public SignalDefinition {
      Objects.requireNonNull(id, "id");
      documentation = List.copyOf(documentation);
      extensionElements = Extensions.copy(extensionElements);
    }

    public static SignalDefinition of(String id, String signalRef) {
      return new SignalDefinition(id, signalRef, List.of(), Map.of());
    }

    @Override
    public Type type() {
      return Type.SIGNAL;
    }
  }

  /**
   * O {@code MessageEventDefinition}: sem {@code messageRef}, só o rascunho o
   * aceita, porque o processo executável precisa dizer qual é a mensagem. Sem
   * {@code operationRef}, vale a operação que a própria plataforma tem para a
   * mensagem ({@link OperationRefs}).
   */
  record MessageDefinition(String id, String messageRef, String operationRef,
      List<Documentation> documentation,
      Map<String, Object> extensionElements) implements EventDefinition {

    public MessageDefinition {
      Objects.requireNonNull(id, "id");
      documentation = List.copyOf(documentation);
      extensionElements = Extensions.copy(extensionElements);
    }

    /** A mensagem trocada pela operação da plataforma. */
    public MessageDefinition(String id, String messageRef,
        List<Documentation> documentation,
        Map<String, Object> extensionElements) {
      this(id, messageRef, null, documentation, extensionElements);
    }

    public static MessageDefinition of(String id, String messageRef) {
      return new MessageDefinition(id, messageRef, List.of(), Map.of());
    }

    @Override
    public Type type() {
      return Type.MESSAGE;
    }
  }

  /**
   * O {@code TimerEventDefinition}: a data, a duração ou o ciclo, em ISO 8601
   * ({@link IsoTime}) ou na expressão que o calcula. O processo executável leva
   * exatamente um dos três; o rascunho pode não ter nenhum.
   *
   * <p>
   * NOTE: {@code timeZone} é o fuso em que o tempo do Início é lido, com o nome
   * da base IANA. Ele não existe no BPMN, e falta ({@code null}) em UTC.
   */
  record TimerDefinition(String id, String timeDate, String timeDuration,
      String timeCycle, List<Documentation> documentation,
      Map<String, Object> extensionElements, String timeZone)
      implements
        EventDefinition {

    public TimerDefinition {
      Objects.requireNonNull(id, "id");
      documentation = List.copyOf(documentation);
      extensionElements = Extensions.copy(extensionElements);
    }

    /** A definição com o tempo lido em UTC. */
    public TimerDefinition(String id, String timeDate, String timeDuration,
        String timeCycle, List<Documentation> documentation,
        Map<String, Object> extensionElements) {
      this(id, timeDate, timeDuration, timeCycle, documentation,
          extensionElements, null);
    }

    /** A mesma definição com o tempo lido no fuso dado. */
    public TimerDefinition in(String zone) {
      return new TimerDefinition(id, timeDate, timeDuration, timeCycle,
          documentation, extensionElements, zone);
    }

    /** O relógio que vence na data. */
    public static TimerDefinition at(String id, String timeDate) {
      return new TimerDefinition(id, timeDate, null, null, List.of(),
          Map.of());
    }

    /** O relógio que vence depois da duração. */
    public static TimerDefinition after(String id, String timeDuration) {
      return new TimerDefinition(id, null, timeDuration, null, List.of(),
          Map.of());
    }

    /** O relógio que vence a cada ocorrência do ciclo ({@link TimerCycle}). */
    public static TimerDefinition every(String id, String timeCycle) {
      return new TimerDefinition(id, null, null, timeCycle, List.of(),
          Map.of());
    }

    @Override
    public Type type() {
      return Type.TIMER;
    }
  }

  /**
   * O {@code TerminateEventDefinition}: o Fim encerra tudo o que está em curso
   * no nível dele. Não refere nada: o término não tem código nem carga.
   */
  record TerminateDefinition(String id, List<Documentation> documentation,
      Map<String, Object> extensionElements) implements EventDefinition {

    public TerminateDefinition {
      Objects.requireNonNull(id, "id");
      documentation = List.copyOf(documentation);
      extensionElements = Extensions.copy(extensionElements);
    }

    public static TerminateDefinition of(String id) {
      return new TerminateDefinition(id, List.of(), Map.of());
    }

    @Override
    public Type type() {
      return Type.TERMINATE;
    }
  }
}
