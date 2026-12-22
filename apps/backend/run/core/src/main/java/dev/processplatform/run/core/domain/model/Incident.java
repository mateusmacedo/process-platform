package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Uma etapa da execução que parou e espera uma pessoa resolver (ADR 0043):
 * a ativação que parou, a etapa, a origem, o estado, o instante em que abriu,
 * o marco (só na espera por vaga vencida), o formulário da etapa (só na
 * tarefa vencida, para o {@code confirm} e as saídas do {@code skip}), a
 * resolução pedida e, na atividade que falhou ou ficou com o efeito incerto
 * (ADR 0044), o motivo que o worker deu.
 *
 * <p>
 * NOTE: aberto, o incidente aceita as resoluções da origem dele; resolvido,
 * guarda a resolução pedida até o motor aplicá-la; fechado, a execução
 * terminou ou a etapa saiu por outro caminho com ele aberto.
 */
public record Incident(IncidentId id, ActivationId activation, String step,
    String stepName, Cause cause, State state, Instant openedAt,
    Optional<String> milestone, Optional<TaskForm> form,
    Optional<IncidentResolution> resolution, Optional<Detail> detail) {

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
        List.of(ResolutionKind.CONFIRM, ResolutionKind.RETRY));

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
     * A origem vem da atividade executada pelo worker (ADR 0044), e o
     * incidente traz o motivo dele.
     */
    public boolean comesFromActivity() {
      return this == ACTIVITY_FAILED || this == UNCERTAIN_EFFECT;
    }
  }

  /**
   * O motivo que o worker de atividades deu para a falha (ADR 0044): o código
   * estável, que falta no efeito incerto informado pelo worker, e a mensagem
   * segura para exibir.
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
    if (detail.isPresent() != cause.comesFromActivity()) {
      throw new IllegalArgumentException(
          "só o incidente da atividade tem o motivo da falha: " + id.value());
    }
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
    return state == State.OPEN ? cause.allowed() : List.of();
  }

  public boolean isOpen() {
    return state == State.OPEN;
  }

  Incident resolvedWith(IncidentResolution chosen) {
    return new Incident(id, activation, step, stepName, cause,
        State.RESOLVED, openedAt, milestone, form, Optional.of(chosen),
        detail);
  }

  /** O incidente aberto de novo, sem a resolução que o motor recusou. */
  Incident reopened() {
    return new Incident(id, activation, step, stepName, cause, State.OPEN,
        openedAt, milestone, form, Optional.empty(), detail);
  }

  /**
   * A etapa saiu por outro caminho: o incidente fecha, também o resolvido,
   * cuja resolução o motor vai recusar.
   */
  Incident withdrawn() {
    return new Incident(id, activation, step, stepName, cause, State.CLOSED,
        openedAt, milestone, form, Optional.empty(), detail);
  }

  /** O incidente aberto fecha; o resolvido fica com a resolução. */
  Incident closed() {
    if (state != State.OPEN) {
      return this;
    }
    return new Incident(id, activation, step, stepName, cause, State.CLOSED,
        openedAt, milestone, form, Optional.empty(), detail);
  }
}
