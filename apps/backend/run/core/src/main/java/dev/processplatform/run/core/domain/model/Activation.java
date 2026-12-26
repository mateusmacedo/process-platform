package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.StepInstance;

/**
 * Uma etapa em curso da execução, à espera de uma pessoa (a tarefa), do
 * movimento do cartão para a coluna de um marco, do relógio (o temporizador),
 * de um sinal (a espera por evento, ADR 0043), de uma mensagem declarada (a
 * espera por evento e a tarefa de recebimento, ADR 0057), da resolução de um
 * incidente (ADR 0043), de uma execução filha (ADR 0043) ou da atividade que
 * o worker executa (ADR 0044).
 *
 * <p>
 * NOTE: {@code step} é o endereço da etapa no desenho e {@code stepName} o
 * nome dela na tela; {@code milestone} só existe na espera de marco,
 * {@code item}, na tarefa de um item de um "para cada" (ADR 0041), e
 * {@code dueAt}, o instante em que vence, na espera por tempo e na espera por
 * sinal ou por mensagem com prazo; as mensagens que a etapa espera ficam em
 * {@link MessageListening}. {@code eventName}, o evento aguardado, e
 * {@code signalReceivedAt}, o instante em que a API registrou o último sinal
 * para ela, só existem na espera por sinal; o evento falta quando o desenho
 * não o define, e então qualquer evento serve. {@code incident} só existe
 * na etapa parada num incidente, e {@code childRun}, a execução filha, só na
 * etapa que a espera. {@code compensationOf}, o endereço da etapa concluída
 * que a tarefa desfaz, só existe na tarefa de compensação da execução
 * cancelada (ADR 0043), que espera uma pessoa e tem o mesmo {@code step}.
 * {@code activityTitle}, o título da atividade do catálogo, só existe na
 * etapa que espera a atividade, e {@code repetition}, a instância, na tarefa
 * da etapa que se repete.
 */
public record Activation(ActivationId id, String step, String stepName,
    Waiting waiting, Optional<String> milestone,
    Optional<TaskForm.Item> item, Optional<Instant> dueAt,
    Optional<String> eventName, Optional<Instant> signalReceivedAt,
    Optional<IncidentId> incident, Optional<RunId> childRun,
    Optional<String> compensationOf, Optional<String> activityTitle,
    Optional<StepInstance> repetition) {

  public enum Waiting {
    PERSON,
    MILESTONE,
    TIME,
    SIGNAL,
    MESSAGE,
    INCIDENT,
    CHILD,
    ACTIVITY
  }

  public Activation {
    Objects.requireNonNull(id, "id");
    Texts.require(step, "a etapa");
    Texts.require(stepName, "o nome da etapa");
    Objects.requireNonNull(waiting, "waiting");
    Objects.requireNonNull(milestone, "milestone");
    if (milestone.isPresent() != (waiting == Waiting.MILESTONE)) {
      throw new IllegalArgumentException(
          "só a espera de marco tem marco: " + id.value());
    }
    Objects.requireNonNull(item, "item");
    if (item.isPresent() && waiting != Waiting.PERSON) {
      throw new IllegalArgumentException(
          "só a tarefa de uma pessoa tem item: " + id.value());
    }
    Objects.requireNonNull(dueAt, "dueAt");
    if (!dueAtFits(waiting, dueAt)) {
      throw new IllegalArgumentException(
          "só a espera por tempo, sempre, e as por sinal e por mensagem, com"
              + " prazo, têm vencimento: " + id.value());
    }
    eventName = Texts.optional(eventName);
    Objects.requireNonNull(signalReceivedAt, "signalReceivedAt");
    boolean signalled = eventName.isPresent() || signalReceivedAt.isPresent();
    if (signalled && waiting != Waiting.SIGNAL) {
      throw new IllegalArgumentException(
          "só a espera por sinal tem evento e sinal recebido: " + id.value());
    }
    Objects.requireNonNull(incident, "incident");
    if (incident.isPresent() != (waiting == Waiting.INCIDENT)) {
      throw new IllegalArgumentException(
          "só a etapa parada num incidente tem incidente: " + id.value());
    }
    Objects.requireNonNull(childRun, "childRun");
    if (childRun.isPresent() != (waiting == Waiting.CHILD)) {
      throw new IllegalArgumentException(
          "só a etapa que espera a filha tem execução filha: " + id.value());
    }
    compensationOf = Texts.optional(compensationOf);
    if (compensationOf.isPresent() && waiting != Waiting.PERSON) {
      throw new IllegalArgumentException(
          "só a tarefa de uma pessoa desfaz uma etapa: " + id.value());
    }
    activityTitle = Texts.optional(activityTitle);
    if (activityTitle.isPresent() != (waiting == Waiting.ACTIVITY)) {
      throw new IllegalArgumentException(
          "só a etapa que espera a atividade tem atividade: " + id.value());
    }
    Objects.requireNonNull(repetition, "repetition");
    if (repetition.isPresent() && waiting != Waiting.PERSON) {
      throw new IllegalArgumentException(
          "só a tarefa de uma pessoa é instância de uma repetição: "
              + id.value());
    }
  }

  /** A etapa em curso que não se repete. */
  public Activation(ActivationId id, String step, String stepName,
      Waiting waiting, Optional<String> milestone,
      Optional<TaskForm.Item> item, Optional<Instant> dueAt,
      Optional<String> eventName, Optional<Instant> signalReceivedAt,
      Optional<IncidentId> incident, Optional<RunId> childRun,
      Optional<String> compensationOf, Optional<String> activityTitle) {
    this(id, step, stepName, waiting, milestone, item, dueAt, eventName,
        signalReceivedAt, incident, childRun, compensationOf, activityTitle,
        Optional.empty());
  }

  /** A etapa em curso que não espera atividade. */
  public Activation(ActivationId id, String step, String stepName,
      Waiting waiting, Optional<String> milestone,
      Optional<TaskForm.Item> item, Optional<Instant> dueAt,
      Optional<String> eventName, Optional<Instant> signalReceivedAt,
      Optional<IncidentId> incident, Optional<RunId> childRun,
      Optional<String> compensationOf) {
    this(id, step, stepName, waiting, milestone, item, dueAt, eventName,
        signalReceivedAt, incident, childRun, compensationOf,
        Optional.empty());
  }

  /** A etapa em curso que não é compensação. */
  public Activation(ActivationId id, String step, String stepName,
      Waiting waiting, Optional<String> milestone,
      Optional<TaskForm.Item> item, Optional<Instant> dueAt,
      Optional<String> eventName, Optional<Instant> signalReceivedAt,
      Optional<IncidentId> incident, Optional<RunId> childRun) {
    this(id, step, stepName, waiting, milestone, item, dueAt, eventName,
        signalReceivedAt, incident, childRun, Optional.empty());
  }

  /** A etapa em curso que não espera execução filha. */
  public Activation(ActivationId id, String step, String stepName,
      Waiting waiting, Optional<String> milestone,
      Optional<TaskForm.Item> item, Optional<Instant> dueAt,
      Optional<String> eventName, Optional<Instant> signalReceivedAt,
      Optional<IncidentId> incident) {
    this(id, step, stepName, waiting, milestone, item, dueAt, eventName,
        signalReceivedAt, incident, Optional.empty());
  }

  /** A etapa em curso que não está parada num incidente. */
  public Activation(ActivationId id, String step, String stepName,
      Waiting waiting, Optional<String> milestone,
      Optional<TaskForm.Item> item, Optional<Instant> dueAt,
      Optional<String> eventName, Optional<Instant> signalReceivedAt) {
    this(id, step, stepName, waiting, milestone, item, dueAt, eventName,
        signalReceivedAt, Optional.empty());
  }

  /** A etapa em curso que não espera sinal. */
  public Activation(ActivationId id, String step, String stepName,
      Waiting waiting, Optional<String> milestone,
      Optional<TaskForm.Item> item, Optional<Instant> dueAt) {
    this(id, step, stepName, waiting, milestone, item, dueAt,
        Optional.empty(), Optional.empty());
  }

  /** A etapa em curso de uma pessoa ou de um marco, sem vencimento próprio. */
  public Activation(ActivationId id, String step, String stepName,
      Waiting waiting, Optional<String> milestone,
      Optional<TaskForm.Item> item) {
    this(id, step, stepName, waiting, milestone, item, Optional.empty());
  }

  /** A etapa em curso que não é item de um "para cada". */
  public Activation(ActivationId id, String step, String stepName,
      Waiting waiting, Optional<String> milestone) {
    this(id, step, stepName, waiting, milestone, Optional.empty());
  }

  /** A tarefa que o formulário descreve, com o item e a instância dela. */
  static Activation ofPerson(ActivationId id, String step, String stepName,
      TaskForm form) {
    return new Activation(id, step, stepName, Waiting.PERSON, Optional.empty(),
        form.item(), Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), form.repetition());
  }

  static Activation ofMilestone(ActivationId id, String step, String stepName,
      String milestone) {
    return new Activation(id, step, stepName, Waiting.MILESTONE,
        Optional.of(milestone));
  }

  static Activation ofTime(ActivationId id, String step, String stepName,
      Instant dueAt) {
    return new Activation(id, step, stepName, Waiting.TIME, Optional.empty(),
        Optional.empty(), Optional.of(dueAt));
  }

  static Activation ofSignal(ActivationId id, String step, String stepName,
      Optional<String> eventName, Optional<Instant> dueAt) {
    return new Activation(id, step, stepName, Waiting.SIGNAL,
        Optional.empty(), Optional.empty(), dueAt, eventName,
        Optional.empty());
  }

  /** A etapa que espera uma mensagem declarada, sem tarefa. */
  static Activation ofMessage(ActivationId id, String step, String stepName,
      Optional<Instant> dueAt) {
    return new Activation(id, step, stepName, Waiting.MESSAGE,
        Optional.empty(), Optional.empty(), dueAt);
  }

  /** A etapa parada no incidente, com o mesmo id da ativação que parou. */
  static Activation ofIncident(ActivationId id, String step, String stepName,
      IncidentId incident) {
    return new Activation(id, step, stepName, Waiting.INCIDENT,
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.of(incident));
  }

  /** A etapa que espera a execução filha, com o id dela (ADR 0043). */
  static Activation ofChild(ActivationId id, String step, String stepName,
      RunId childRun) {
    return new Activation(id, step, stepName, Waiting.CHILD,
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.of(childRun));
  }

  /**
   * A etapa que espera a atividade que o worker executa (ADR 0044), com o
   * título dela no catálogo.
   */
  static Activation ofActivity(ActivationId id, String step, String stepName,
      String activityTitle) {
    return new Activation(id, step, stepName, Waiting.ACTIVITY,
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.of(activityTitle));
  }

  /**
   * A tarefa que desfaz a etapa concluída do endereço dado (ADR 0043), no
   * mesmo endereço.
   */
  static Activation ofCompensation(ActivationId id, String compensationOf,
      String stepName) {
    return new Activation(id, compensationOf, stepName, Waiting.PERSON,
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.empty(), Optional.empty(),
        Optional.empty(), Optional.of(compensationOf));
  }

  /**
   * A tarefa avulsa, que quem conduz a execução pediu (ADR 0043). WHY: ela não
   * tem etapa no desenho, e o endereço dela é a própria ativação; nenhuma
   * etapa do desenho tem o endereço igual ao id de uma ativação.
   */
  public boolean isAdHoc() {
    return waiting == Waiting.PERSON && step.equals(id.value());
  }

  /** A tarefa de compensação (ADR 0043). */
  boolean isCompensation() {
    return compensationOf.isPresent();
  }

  boolean awaits(String milestoneKey) {
    return milestone.filter(milestoneKey::equals).isPresent();
  }

  /**
   * Espera um sinal com esse evento: o aguardado ou, sem evento no desenho,
   * qualquer um.
   */
  boolean awaitsSignal(String event) {
    if (waiting != Waiting.SIGNAL) {
      return false;
    }
    return eventName.map(event::equals).orElse(true);
  }

  /** A mesma espera, com o sinal que a API registrou no instante dado. */
  Activation signalled(Instant at) {
    return new Activation(id, step, stepName, waiting, milestone, item,
        dueAt, eventName, Optional.of(at), incident, childRun,
        compensationOf, activityTitle, repetition);
  }

  private static boolean dueAtFits(Waiting waiting, Optional<Instant> dueAt) {
    return switch (waiting) {
      case TIME -> dueAt.isPresent();
      case SIGNAL, MESSAGE -> true;
      case PERSON, MILESTONE, INCIDENT, CHILD, ACTIVITY -> dueAt.isEmpty();
    };
  }
}
