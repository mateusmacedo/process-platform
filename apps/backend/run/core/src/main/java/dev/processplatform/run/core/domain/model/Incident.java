package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Uma etapa da execução que parou e espera uma pessoa resolver (ADR 0043):
 * a ativação que parou, a etapa, a origem, o estado, o instante em que abriu,
 * o marco (só na espera por vaga vencida), o formulário da etapa (só na
 * tarefa vencida, para o {@code confirm} e as saídas do {@code skip}), a
 * resolução pedida, o motivo (o do worker na atividade que falhou ou ficou com
 * o efeito incerto, ADR 0044, o erro lançado no erro sem captura, as voltas
 * feitas no ciclo que passou do máximo, ADR 0041, por que a origem da
 * repetição não se calculou e por que a borda que se repete parou) e, no
 * efeito incerto de versão que tem eventos de erro, se ele aceita ser
 * registrado como falha.
 *
 * <p>
 * NOTE: aberto, o incidente aceita as resoluções da origem dele; resolvido,
 * guarda a resolução pedida até o motor aplicá-la; fechado, a execução
 * terminou ou a etapa saiu por outro caminho com ele aberto.
 */
public record Incident(IncidentId id, ActivationId activation, String step,
    String stepName, Cause cause, State state, Instant openedAt,
    Optional<String> milestone, Optional<TaskForm> form,
    Optional<IncidentResolution> resolution, Optional<Detail> detail,
    boolean acceptsFailure) {

  /** De onde o incidente veio, com as resoluções que cada origem aceita. */
  public enum Cause {
    TASK_EXPIRED("task-expired", List.of(ResolutionKind.RETRY,
        ResolutionKind.SKIP, ResolutionKind.CONFIRM, ResolutionKind.REASSIGN)),
    CAPACITY_EXPIRED("capacity-expired",
        List.of(ResolutionKind.RETRY, ResolutionKind.SKIP)),
    CHILD_FAILED("child-failed", List.of(ResolutionKind.RETRY,
        ResolutionKind.SKIP, ResolutionKind.CONFIRM)),
    ACTIVITY_FAILED("activity-failed", List.of(ResolutionKind.RETRY,
        ResolutionKind.SKIP, ResolutionKind.CONFIRM)),
    UNCERTAIN_EFFECT("uncertain-effect",
        List.of(ResolutionKind.CONFIRM, ResolutionKind.RETRY)),
    UNHANDLED_ERROR("unhandled-error", List.of(ResolutionKind.CONFIRM)),
    CYCLE_LIMIT("cycle-limit", List.of(ResolutionKind.RETRY)),
    REPETITION_INPUT("repetition-input", List.of(ResolutionKind.RETRY)),
    TIMER_NOT_EVALUATED("timer-not-evaluated", List.of(ResolutionKind.SKIP)),
    HISTORY_LIMIT("history-limit", List.of(ResolutionKind.RETRY));

    private final String value;
    private final List<ResolutionKind> allowed;

    Cause(String value, List<ResolutionKind> allowed) {
      this.value = value;
      this.allowed = allowed;
    }

    public String value() {
      return value;
    }

    public List<ResolutionKind> allowed() {
      return allowed;
    }

    /**
     * A origem vem da atividade executada pelo worker (ADR 0044), que conta a
     * tentativa na chave do efeito.
     */
    public boolean comesFromActivity() {
      return this == ACTIVITY_FAILED || this == UNCERTAIN_EFFECT;
    }

    /**
     * A origem vem do relógio de uma borda que se repete: a repetição que não
     * se calcula e a que parou porque o histórico do motor está no limite. A
     * atividade segue aberta, e o incidente fica numa ativação própria.
     */
    public boolean comesFromBoundaryClock() {
      return this == TIMER_NOT_EVALUATED || this == HISTORY_LIMIT;
    }

    /** O incidente diz o que aconteceu, e não só onde parou. */
    public boolean carriesDetail() {
      return comesFromActivity() || comesFromBoundaryClock()
          || this == UNHANDLED_ERROR || this == CYCLE_LIMIT
          || this == REPETITION_INPUT;
    }
  }

  /**
   * O motivo da parada: o código estável, que falta no efeito incerto
   * informado pelo worker e no erro sem código, e a mensagem segura para
   * exibir.
   */
  public record Detail(Optional<String> code, String message) {

    public Detail {
      code = Texts.optional(code);
      Texts.require(message, "a mensagem da falha");
    }
  }

  public enum State {
    OPEN("open"),
    RESOLVED("resolved"),
    CLOSED("closed");

    private final String value;

    State(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  public Incident {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(activation, "activation");
    Texts.require(step, "a etapa");
    Texts.require(stepName, "o nome da etapa");
    Objects.requireNonNull(cause, "cause");
    Objects.requireNonNull(state, "state");
    Objects.requireNonNull(openedAt, "openedAt");
    milestone = Texts.optional(milestone);
    if (milestone.isPresent() != (cause == Cause.CAPACITY_EXPIRED)) {
      throw new IllegalArgumentException(
          "só a espera por vaga vencida tem marco: " + id.value());
    }
    Objects.requireNonNull(form, "form");
    Objects.requireNonNull(resolution, "resolution");
    if (resolution.isPresent() != (state == State.RESOLVED)) {
      throw new IllegalArgumentException(
          "só o incidente resolvido tem resolução: " + id.value());
    }
    Objects.requireNonNull(detail, "detail");
    if (detail.isPresent() != cause.carriesDetail()) {
      throw new IllegalArgumentException(
          "só o incidente da atividade, o do erro sem captura, o do ciclo, o da"
              + " repetição e o do relógio da borda têm o motivo: "
              + id.value());
    }
    if (acceptsFailure && cause != Cause.UNCERTAIN_EFFECT) {
      throw new IllegalArgumentException(
          "só o efeito incerto pode ser registrado como falha: " + id.value());
    }
  }

  /** O incidente que não aceita ser registrado como falha. */
  public Incident(IncidentId id, ActivationId activation, String step,
      String stepName, Cause cause, State state, Instant openedAt,
      Optional<String> milestone, Optional<TaskForm> form,
      Optional<IncidentResolution> resolution, Optional<Detail> detail) {
    this(id, activation, step, stepName, cause, state, openedAt, milestone,
        form, resolution, detail, false);
  }

  /** O incidente que não vem da atividade, sem o motivo da falha. */
  public Incident(IncidentId id, ActivationId activation, String step,
      String stepName, Cause cause, State state, Instant openedAt,
      Optional<String> milestone, Optional<TaskForm> form,
      Optional<IncidentResolution> resolution) {
    this(id, activation, step, stepName, cause, state, openedAt, milestone,
        form, resolution, Optional.empty());
  }

  static Incident opened(IncidentId id, ActivationId activation, String step,
      String stepName, Cause cause, Optional<String> milestone,
      Optional<TaskForm> form, Optional<Detail> detail, Instant at) {
    return new Incident(id, activation, step, stepName, cause, State.OPEN, at,
        milestone, form, Optional.empty(), detail);
  }

  /** As resoluções que o incidente aceita agora: as da origem, se aberto. */
  public List<ResolutionKind> allowedResolutions() {
    if (state != State.OPEN) {
      return List.of();
    }
    if (!acceptsFailure) {
      return cause.allowed();
    }
    List<ResolutionKind> allowed = new ArrayList<>(cause.allowed());
    allowed.add(ResolutionKind.FAIL);
    return List.copyOf(allowed);
  }

  public boolean isOpen() {
    return state == State.OPEN;
  }

  /** O incidente aberto do efeito incerto que pode virar falha. */
  Incident acceptingFailure() {
    return new Incident(id, activation, step, stepName, cause, state, openedAt,
        milestone, form, resolution, detail, true);
  }

  Incident resolvedWith(IncidentResolution chosen) {
    return moved(State.RESOLVED, Optional.of(chosen));
  }

  /** O incidente aberto de novo, sem a resolução que o motor recusou. */
  Incident reopened() {
    return moved(State.OPEN, Optional.empty());
  }

  /**
   * A etapa saiu por outro caminho: o incidente fecha, também o resolvido,
   * cuja resolução o motor vai recusar.
   */
  Incident withdrawn() {
    return moved(State.CLOSED, Optional.empty());
  }

  /** O incidente aberto fecha; o resolvido fica com a resolução. */
  Incident closed() {
    if (state != State.OPEN) {
      return this;
    }
    return moved(State.CLOSED, Optional.empty());
  }

  private Incident moved(State next,
      Optional<IncidentResolution> requested) {
    return new Incident(id, activation, step, stepName, cause, next, openedAt,
        milestone, form, requested, detail, acceptsFailure);
  }
}
