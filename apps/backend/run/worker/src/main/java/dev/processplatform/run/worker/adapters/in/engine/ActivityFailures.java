package dev.processplatform.run.worker.adapters.in.engine;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import dev.processplatform.run.core.domain.model.Incident;
import io.temporal.common.converter.Values;
import io.temporal.failure.ActivityFailure;
import io.temporal.failure.ApplicationFailure;
import io.temporal.failure.TimeoutFailure;

/**
 * Como a atividade do worker Go vira incidente (ADR 0044): a falha
 * permanente ({@code ActivityFailed}) e a transitória que esgotou as
 * tentativas ({@code ActivityTransient}) abrem {@code activity-failed}, com o
 * código e a mensagem do worker; o efeito incerto ({@code UncertainEffect})
 * abre {@code uncertain-effect}, com a mensagem. A atividade que nem sai do
 * workflow (fora do catálogo, entrada que não se calcula, conexão que não
 * existe mais) e a saída que o formulário do resultado recusa também abrem
 * {@code activity-failed}, com o código próprio. Nas versões com eventos de
 * erro, o {@code activity-failed} vira antes um erro do processo, que a borda
 * pode capturar.
 *
 * <p>
 * WHY: o prazo estourado na última tentativa e a falha de outro tipo (o
 * pânico do worker, por exemplo) também abrem {@code uncertain-effect}: a
 * chamada pode ter saído, e a atividade sem repetição segura não deve seguir
 * sem uma pessoa conferir o efeito.
 */
final class ActivityFailures {

  static final String FAILED = "ActivityFailed";
  static final String TRANSIENT = "ActivityTransient";
  static final String UNCERTAIN = "UncertainEffect";
  static final String TIMEOUT = "timeout";
  static final String INTERNAL = "internal";
  static final String INVALID_OUTPUT = "invalid_output";
  static final String UNKNOWN_ACTIVITY = "unknown_activity";
  static final String INVALID_INPUT = "invalid_input";
  static final String CONNECTION_NOT_FOUND = "connection_not_found";
  static final String EFFECT_UNCERTAIN = "effect_uncertain";
  static final String EFFECT_UNCERTAIN_MESSAGE = "O efeito da atividade ficou"
      + " incerto e foi registrado como falha.";
  static final String TIMEOUT_MESSAGE = "A atividade passou do prazo sem"
      + " resposta; o efeito pode ter acontecido.";
  static final String INTERNAL_MESSAGE = "A atividade falhou sem um motivo"
      + " conhecido; o efeito pode ter acontecido.";

  private ActivityFailures() {
  }

  /** O detalhe da falha, como o worker Go o escreve. */
  @JsonIgnoreProperties(ignoreUnknown = true)
  record Detail(String code, String message) {
  }

  /** A atividade do bloco não está no catálogo do worker. */
  static Incident.Detail unknownActivity() {
    return new Incident.Detail(Optional.of(UNKNOWN_ACTIVITY),
        "A atividade do bloco não está no catálogo.");
  }

  /** A entrada não se calcula, com os problemas de cada campo. */
  static Incident.Detail invalidInput(List<String> problems) {
    return new Incident.Detail(Optional.of(INVALID_INPUT),
        "A entrada da atividade não pôde ser calculada: "
            + String.join("; ", problems));
  }

  /** A conexão do bloco não existe mais no espaço. */
  static Incident.Detail connectionMissing() {
    return new Incident.Detail(Optional.of(CONNECTION_NOT_FOUND),
        "A conexão do bloco não existe mais no espaço.");
  }

  /**
   * A saída que o formulário do resultado recusa, com a recusa do
   * interpretador.
   */
  static Incident.Detail invalidOutput(String refusal) {
    return new Incident.Detail(Optional.of(INVALID_OUTPUT),
        "O resultado da atividade não serve aos campos do resultado: "
            + refusal);
  }

  /** O efeito incerto que uma pessoa registrou como falha. */
  static Incident.Detail registeredAsFailure() {
    return new Incident.Detail(Optional.of(EFFECT_UNCERTAIN),
        EFFECT_UNCERTAIN_MESSAGE);
  }

  /** O código do erro que a falha da atividade lança no processo. */
  static String errorCodeOf(Incident.Detail detail) {
    return detail.code().orElse(INTERNAL);
  }

  /** A carga do erro da atividade: o código e a mensagem da falha. */
  static Map<String, Object> errorValues(Incident.Detail detail) {
    return Map.of("code", errorCodeOf(detail), "message", detail.message());
  }

  /** A origem do incidente que a falha do Temporal abre. */
  static Incident.Cause causeOf(Throwable failure) {
    Throwable reason = unwrapped(failure);
    boolean failed = reason instanceof ApplicationFailure application
        && (FAILED.equals(application.getType())
            || TRANSIENT.equals(application.getType()));
    return failed
        ? Incident.Cause.ACTIVITY_FAILED
        : Incident.Cause.UNCERTAIN_EFFECT;
  }

  /** O motivo que a tela mostra no incidente da falha do Temporal. */
  static Incident.Detail detailOf(Throwable failure) {
    Throwable reason = unwrapped(failure);
    if (reason instanceof ApplicationFailure application
        && isKnown(application.getType())) {
      Detail detail = written(application);
      String message = detail.message() == null || detail.message().isBlank()
          ? application.getOriginalMessage()
          : detail.message();
      return new Incident.Detail(Optional.ofNullable(detail.code()),
          message);
    }
    if (reason instanceof TimeoutFailure) {
      return new Incident.Detail(Optional.of(TIMEOUT), TIMEOUT_MESSAGE);
    }
    return new Incident.Detail(Optional.of(INTERNAL), INTERNAL_MESSAGE);
  }

  private static boolean isKnown(String type) {
    return FAILED.equals(type) || TRANSIENT.equals(type)
        || UNCERTAIN.equals(type);
  }

  private static Throwable unwrapped(Throwable failure) {
    if (failure instanceof ActivityFailure activity
        && activity.getCause() != null) {
      return activity.getCause();
    }
    return failure;
  }

  private static Detail written(ApplicationFailure application) {
    Values details = application.getDetails();
    if (details.getSize() == 0) {
      return new Detail(null, null);
    }
    return details.get(0, Detail.class);
  }
}
