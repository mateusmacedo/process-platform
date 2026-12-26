package dev.processplatform.process.adapters.in.rest;

import java.util.List;
import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.media.SchemaProperty;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.NodeKind;
import dev.processplatform.process.graph.domain.model.RunEffect;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunTimer;
import dev.processplatform.process.graph.domain.model.StepRepetition;

/**
 * Um passo da trilha, com o {@code type} em kebab-case no lugar do nome do
 * registro do núcleo ({@code StepOpened} vira {@code step-opened}).
 *
 * <p>
 * NOTE: {@code step} é o endereço da etapa e {@code name} o nome dela na
 * tela. O {@code switch} sobre o efeito do núcleo não tem {@code default}:
 * efeito novo no núcleo não compila até ganhar a sua forma aqui.
 *
 * <p>
 * NOTE: o {@code type} não é campo de registro nenhum: o Jackson o escreve
 * pelo {@code @JsonTypeInfo}, e o SmallRye OpenAPI não lê o
 * {@code @JsonSubTypes}. Por isso o contrato o declara à parte, com o
 * {@code @Schema} da interface (o {@code oneOf}) e o de cada variante (o
 * {@code type} fixo), todos com os nomes de {@link SimulationEffectTypes}.
 * Variante nova entra no {@code @JsonSubTypes} e no {@code oneOf}. O contrato
 * não declara o {@code discriminator}: o validador do e2e (Ajv, modo estrito)
 * recusa a palavra, e o {@code type} fixo de cada variante já basta para o
 * {@code oneOf} escolher uma só.
 */
@Schema(oneOf = {
    SimulationEffectResponse.ProcessStarted.class,
    SimulationEffectResponse.StepOpened.class,
    SimulationEffectResponse.StepResolved.class,
    SimulationEffectResponse.DecisionTaken.class,
    SimulationEffectResponse.DecisionLeftToPerson.class,
    SimulationEffectResponse.ExceptionRaised.class,
    SimulationEffectResponse.SubprocessEntered.class,
    SimulationEffectResponse.SubprocessFinished.class,
    SimulationEffectResponse.MilestoneReached.class,
    SimulationEffectResponse.PathEnded.class,
    SimulationEffectResponse.ProcessFinished.class,
    SimulationEffectResponse.NodeProblem.class,
    SimulationEffectResponse.LoopPassed.class,
    SimulationEffectResponse.ErrorThrown.class,
    SimulationEffectResponse.ErrorCaught.class,
    SimulationEffectResponse.ErrorUnresolved.class,
    SimulationEffectResponse.ErrorPropagated.class,
    SimulationEffectResponse.EscalationThrown.class,
    SimulationEffectResponse.EscalationCaught.class,
    SimulationEffectResponse.EscalationUnresolved.class,
    SimulationEffectResponse.EscalationPropagated.class,
    SimulationEffectResponse.SignalThrown.class,
    SimulationEffectResponse.SignalCaught.class,
    SimulationEffectResponse.SubscriptionOpened.class,
    SimulationEffectResponse.SubscriptionClosed.class,
    SimulationEffectResponse.CycleStopped.class,
    SimulationEffectResponse.MessageSent.class,
    SimulationEffectResponse.MessageCaught.class,
    SimulationEffectResponse.MessageMismatched.class,
    SimulationEffectResponse.MessageWaitOpened.class,
    SimulationEffectResponse.MessageWaitClosed.class,
    SimulationEffectResponse.CorrelationUpdated.class,
    SimulationEffectResponse.CorrelationMismatched.class,
    SimulationEffectResponse.CorrelationNotEvaluated.class,
    SimulationEffectResponse.RepetitionStarted.class,
    SimulationEffectResponse.RepetitionEnded.class,
    SimulationEffectResponse.RepetitionProblem.class,
    SimulationEffectResponse.RepetitionStopped.class,
    SimulationEffectResponse.BoundaryTimerArmed.class,
    SimulationEffectResponse.BoundaryTimerCarried.class,
    SimulationEffectResponse.BoundaryTriggered.class,
    SimulationEffectResponse.ScopeTerminated.class,
    SimulationEffectResponse.EventRaceDecided.class})
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
    @JsonSubTypes.Type(value = SimulationEffectResponse.ProcessStarted.class,
        name = SimulationEffectTypes.PROCESS_STARTED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.StepOpened.class,
        name = SimulationEffectTypes.STEP_OPENED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.StepResolved.class,
        name = SimulationEffectTypes.STEP_RESOLVED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.DecisionTaken.class,
        name = SimulationEffectTypes.DECISION_TAKEN),
    @JsonSubTypes.Type(
        value = SimulationEffectResponse.DecisionLeftToPerson.class,
        name = SimulationEffectTypes.DECISION_LEFT_TO_PERSON),
    @JsonSubTypes.Type(value = SimulationEffectResponse.ExceptionRaised.class,
        name = SimulationEffectTypes.EXCEPTION_RAISED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.SubprocessEntered.class,
        name = SimulationEffectTypes.SUBPROCESS_ENTERED),
    @JsonSubTypes.Type(
        value = SimulationEffectResponse.SubprocessFinished.class,
        name = SimulationEffectTypes.SUBPROCESS_FINISHED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.MilestoneReached.class,
        name = SimulationEffectTypes.MILESTONE_REACHED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.PathEnded.class,
        name = SimulationEffectTypes.PATH_ENDED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.ProcessFinished.class,
        name = SimulationEffectTypes.PROCESS_FINISHED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.NodeProblem.class,
        name = SimulationEffectTypes.NODE_PROBLEM),
    @JsonSubTypes.Type(value = SimulationEffectResponse.LoopPassed.class,
        name = SimulationEffectTypes.LOOP_PASSED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.ErrorThrown.class,
        name = SimulationEffectTypes.ERROR_THROWN),
    @JsonSubTypes.Type(value = SimulationEffectResponse.ErrorCaught.class,
        name = SimulationEffectTypes.ERROR_CAUGHT),
    @JsonSubTypes.Type(value = SimulationEffectResponse.ErrorUnresolved.class,
        name = SimulationEffectTypes.ERROR_UNRESOLVED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.ErrorPropagated.class,
        name = SimulationEffectTypes.ERROR_PROPAGATED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.EscalationThrown.class,
        name = SimulationEffectTypes.ESCALATION_THROWN),
    @JsonSubTypes.Type(value = SimulationEffectResponse.EscalationCaught.class,
        name = SimulationEffectTypes.ESCALATION_CAUGHT),
    @JsonSubTypes.Type(
        value = SimulationEffectResponse.EscalationUnresolved.class,
        name = SimulationEffectTypes.ESCALATION_UNRESOLVED),
    @JsonSubTypes.Type(
        value = SimulationEffectResponse.EscalationPropagated.class,
        name = SimulationEffectTypes.ESCALATION_PROPAGATED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.SignalThrown.class,
        name = SimulationEffectTypes.SIGNAL_THROWN),
    @JsonSubTypes.Type(value = SimulationEffectResponse.SignalCaught.class,
        name = SimulationEffectTypes.SIGNAL_CAUGHT),
    @JsonSubTypes.Type(
        value = SimulationEffectResponse.SubscriptionOpened.class,
        name = SimulationEffectTypes.SUBSCRIPTION_OPENED),
    @JsonSubTypes.Type(
        value = SimulationEffectResponse.SubscriptionClosed.class,
        name = SimulationEffectTypes.SUBSCRIPTION_CLOSED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.CycleStopped.class,
        name = SimulationEffectTypes.CYCLE_STOPPED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.MessageSent.class,
        name = SimulationEffectTypes.MESSAGE_SENT),
    @JsonSubTypes.Type(value = SimulationEffectResponse.MessageCaught.class,
        name = SimulationEffectTypes.MESSAGE_CAUGHT),
    @JsonSubTypes.Type(value = SimulationEffectResponse.MessageMismatched.class,
        name = SimulationEffectTypes.MESSAGE_MISMATCHED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.MessageWaitOpened.class,
        name = SimulationEffectTypes.MESSAGE_WAIT_OPENED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.MessageWaitClosed.class,
        name = SimulationEffectTypes.MESSAGE_WAIT_CLOSED),
    @JsonSubTypes.Type(
        value = SimulationEffectResponse.CorrelationUpdated.class,
        name = SimulationEffectTypes.CORRELATION_UPDATED),
    @JsonSubTypes.Type(
        value = SimulationEffectResponse.CorrelationMismatched.class,
        name = SimulationEffectTypes.CORRELATION_MISMATCHED),
    @JsonSubTypes.Type(
        value = SimulationEffectResponse.CorrelationNotEvaluated.class,
        name = SimulationEffectTypes.CORRELATION_NOT_EVALUATED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.RepetitionStarted.class,
        name = SimulationEffectTypes.REPETITION_STARTED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.RepetitionEnded.class,
        name = SimulationEffectTypes.REPETITION_ENDED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.RepetitionProblem.class,
        name = SimulationEffectTypes.REPETITION_PROBLEM),
    @JsonSubTypes.Type(value = SimulationEffectResponse.RepetitionStopped.class,
        name = SimulationEffectTypes.REPETITION_STOPPED),
    @JsonSubTypes.Type(
        value = SimulationEffectResponse.BoundaryTimerArmed.class,
        name = SimulationEffectTypes.BOUNDARY_TIMER_ARMED),
    @JsonSubTypes.Type(
        value = SimulationEffectResponse.BoundaryTimerCarried.class,
        name = SimulationEffectTypes.BOUNDARY_TIMER_CARRIED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.BoundaryTriggered.class,
        name = SimulationEffectTypes.BOUNDARY_TRIGGERED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.ScopeTerminated.class,
        name = SimulationEffectTypes.SCOPE_TERMINATED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.EventRaceDecided.class,
        name = SimulationEffectTypes.EVENT_RACE_DECIDED)})
public sealed interface SimulationEffectResponse {
  /**
   * O processo começou. Quando a simulação diz por qual Início, {@code step} e
   * {@code name} são os dele; {@code trigger} é o tipo do evento que o
   * iniciou, como {@code message}, e {@code eventName} o nome do sinal ou da
   * mensagem. O que falta não aparece no JSON.
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.PROCESS_STARTED))
  record ProcessStarted(String step, String name, String trigger,
      String eventName) implements SimulationEffectResponse {

    static ProcessStarted at(String step, String name,
        EventDefinition.Type trigger, String eventName) {
      return new ProcessStarted(step, name,
          trigger == null ? null : trigger.value(), eventName);
    }
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.STEP_OPENED))
  record StepOpened(String step, String token, String kind, String name,
      @Schema(nullable = true) String waiting)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.STEP_RESOLVED))
  record StepResolved(String step, String name, String by,
      List<ExitTaken> exits, List<Entry> entries,
      @Schema(nullable = true) String note)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.DECISION_TAKEN))
  record DecisionTaken(String step, String name, List<ExitTaken> exits,
      boolean byDefault) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.DECISION_LEFT_TO_PERSON))
  record DecisionLeftToPerson(String step, String name, String reason)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.EXCEPTION_RAISED))
  record ExceptionRaised(String step, String name, String exception,
      String exceptionName, boolean interrupting,
      @Schema(nullable = true) String note,
      @Schema(nullable = true) String origin)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.SUBPROCESS_ENTERED))
  record SubprocessEntered(String step, String name,
      Map<String, Object> inputs) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.SUBPROCESS_FINISHED))
  record SubprocessFinished(String step, String name,
      Map<String, Object> outputs) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.MILESTONE_REACHED))
  record MilestoneReached(String step, String name, String milestone)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.PATH_ENDED))
  record PathEnded(String step, String name,
      SimulationResponse.Outcome outcome) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.PROCESS_FINISHED))
  record ProcessFinished(SimulationResponse.Outcome outcome)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.NODE_PROBLEM))
  record NodeProblem(String step, String name, String code, String message)
      implements
        SimulationEffectResponse {
  }

  /**
   * A passagem por um Laço: a contada ({@code pass}, de 1 em diante), o
   * máximo e se ela foi além dele e seguiu pelo limite atingido.
   */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.LOOP_PASSED))
  record LoopPassed(String step, String name, int pass, int maxPasses,
      boolean exhausted) implements SimulationEffectResponse {
  }

  /**
   * O ciclo sem Laço que passou do máximo de voltas e parou na Convergência em
   * que a volta entra.
   */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.CYCLE_STOPPED))
  record CycleStopped(String step, String name, String token, int maxPasses)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.ERROR_THROWN))
  record ErrorThrown(String step, String name,
      @Schema(nullable = true) String errorCode, String errorName,
      String origin) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.ERROR_CAUGHT))
  record ErrorCaught(String step, String name, String exception,
      String exceptionName, @Schema(nullable = true) String errorCode)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.ERROR_UNRESOLVED))
  record ErrorUnresolved(String step, String name, String token,
      @Schema(nullable = true) String errorCode, String errorName,
      String origin) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.ERROR_PROPAGATED))
  record ErrorPropagated(@Schema(nullable = true) String errorCode,
      String errorName, Map<String, Object> values)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.ESCALATION_THROWN))
  record EscalationThrown(String step, String name,
      @Schema(nullable = true) String escalationCode, String escalationName,
      String origin) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.ESCALATION_CAUGHT))
  record EscalationCaught(String step, String name, String exception,
      String exceptionName, @Schema(nullable = true) String escalationCode,
      boolean interrupting) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.ESCALATION_UNRESOLVED))
  record EscalationUnresolved(String step, String name,
      @Schema(nullable = true) String escalationCode, String escalationName,
      String origin) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.ESCALATION_PROPAGATED))
  record EscalationPropagated(
      @Schema(nullable = true) String escalationCode, String escalationName,
      Map<String, Object> values) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.SIGNAL_THROWN))
  record SignalThrown(String step, String name,
      String signalName,
      Map<String, Object> values) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.SIGNAL_CAUGHT))
  record SignalCaught(String step, String name, String exception,
      String exceptionName, String signalName,
      boolean interrupting) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.SUBSCRIPTION_OPENED))
  record SubscriptionOpened(String step, String token,
      @Schema(nullable = true) String signalName)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.SUBSCRIPTION_CLOSED))
  record SubscriptionClosed(String step, String token,
      @Schema(nullable = true) String signalName)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.MESSAGE_SENT))
  record MessageSent(String step, String name, String messageName,
      Map<String, Object> values) implements SimulationEffectResponse {
  }

  /**
   * A borda recebeu a mensagem; {@code cancelledActivities} são as fichas das
   * atividades em curso que ela interrompeu.
   */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.MESSAGE_CAUGHT))
  record MessageCaught(String step, String token, String name,
      String exception, String exceptionName, String messageName,
      boolean interrupting, List<String> cancelledActivities)
      implements
        SimulationEffectResponse {
  }

  /** Os campos da carga recebida cujo valor não é do tipo deles. */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.MESSAGE_MISMATCHED))
  record MessageMismatched(String step, String name, String messageName,
      List<String> fields) implements SimulationEffectResponse {
  }

  /** {@code exception} é a borda que espera, ou nulo quando é a etapa. */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.MESSAGE_WAIT_OPENED))
  record MessageWaitOpened(String step, String token,
      @Schema(nullable = true) String exception, String messageName)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.MESSAGE_WAIT_CLOSED))
  record MessageWaitClosed(String step, String token,
      @Schema(nullable = true) String exception, String messageName)
      implements
        SimulationEffectResponse {
  }

  /**
   * A chave de correlação ganhou ou trocou de valor; {@code origin} diz se foi
   * pela mensagem enviada ({@code sent}) ou recebida ({@code received}) na
   * etapa, ou pelos dados do processo ({@code context}).
   *
   * <p>
   * NOTE: pelos dados do processo não há mensagem, e a etapa só vem quando a
   * chave é a de uma versão chamada: é o subprocesso que a chama.
   */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.CORRELATION_UPDATED))
  record CorrelationUpdated(@Schema(nullable = true) String step,
      @Schema(nullable = true) String name,
      @Schema(nullable = true) String messageName, String key, String keyName,
      String origin)
      implements
        SimulationEffectResponse {
  }

  /** Os nomes das chaves em que a mensagem enviada leva outro valor. */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.CORRELATION_MISMATCHED))
  record CorrelationMismatched(String step, String name, String messageName,
      List<String> keys) implements SimulationEffectResponse {
  }

  /** Os nomes das propriedades de correlação que ficaram sem valor. */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.CORRELATION_NOT_EVALUATED))
  record CorrelationNotEvaluated(String step, String name, String messageName,
      List<String> properties) implements SimulationEffectResponse {
  }

  /**
   * A tarefa humana ou a aprovação que se repete começou: como ({@code
   * parallel} ou {@code sequential}) e com quantas instâncias.
   */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.REPETITION_STARTED))
  record RepetitionStarted(String step, String name, String mode,
      int instances) implements SimulationEffectResponse {
  }

  /**
   * A repetição terminou: quantas instâncias abriram, quantas responderam e
   * quantas saíram sem resposta. {@code ending} diz por quê:
   * {@code all_instances}, {@code completion_condition}, {@code interrupted} ou
   * {@code path_ended}.
   */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.REPETITION_ENDED))
  record RepetitionEnded(String step, String name, String mode, int created,
      int completed, int terminated, String ending)
      implements
        SimulationEffectResponse {
  }

  /** A condição de conclusão não se calculou, e a repetição segue. */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.REPETITION_PROBLEM))
  record RepetitionProblem(String step, String name, String expression,
      String message) implements SimulationEffectResponse {
  }

  /** A origem não deu as instâncias, e a etapa parou na ficha. */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.REPETITION_STOPPED))
  record RepetitionStopped(String step, String name, String token,
      String message) implements SimulationEffectResponse {
  }

  /**
   * O relógio de uma borda armou, com a data, a duração ou a repetição já
   * calculada e, na repetição, o número da ocorrência que ele espera.
   */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.BOUNDARY_TIMER_ARMED))
  record BoundaryTimerArmed(String step, String token, String exception,
      String exceptionName, @Schema(nullable = true) String timeDate,
      @Schema(nullable = true) String timeDuration,
      @Schema(nullable = true) String timeCycle,
      @Schema(nullable = true) Integer occurrence)
      implements
        SimulationEffectResponse {
  }

  /** O relógio da borda seguiu para a ficha nova da mesma ativação. */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.BOUNDARY_TIMER_CARRIED))
  record BoundaryTimerCarried(String step, String token, String exception,
      String previousToken) implements SimulationEffectResponse {
  }

  /**
   * O gatilho da borda aconteceu; {@code trigger} é o tipo da definição, como
   * {@code timer}, e {@code occurrence} é o número da ocorrência da repetição.
   */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.BOUNDARY_TRIGGERED))
  record BoundaryTriggered(String step, String token, String name,
      String exception, String exceptionName, String trigger,
      boolean interrupting, List<String> cancelledActivities,
      int cancelledItems, @Schema(nullable = true) Integer occurrence)
      implements
        SimulationEffectResponse {
  }

  /**
   * Um Fim de término encerrou o que estava em curso no nível dele:
   * {@code scope} é o subprocesso, ou nulo na raiz, {@code step} é o Fim, e
   * {@code droppedArrivals} conta os caminhos que ainda iam chegar a um bloco.
   */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.SCOPE_TERMINATED))
  record ScopeTerminated(@Schema(nullable = true) String scope, String step,
      String name, List<String> cancelledActivities, int cancelledSteps,
      int cancelledItems, int droppedArrivals)
      implements
        SimulationEffectResponse {
  }

  /**
   * O primeiro evento a ocorrer decidiu a decisão por evento {@code step}:
   * {@code winner} é a etapa do caminho seguido, na ficha {@code token}, e
   * {@code lost}, as esperas que deixaram de valer.
   */
  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = SimulationEffectTypes.EVENT_RACE_DECIDED))
  record EventRaceDecided(String step, String name, String winner,
      String winnerName, String token, List<LostWait> lost)
      implements
        SimulationEffectResponse {
  }

  /** Uma espera que perdeu a corrida para o primeiro evento. */
  record LostWait(String step, String token, String name) {

    static LostWait of(RunEffect.LostWait wait) {
      return new LostWait(wait.step(), wait.token(), wait.name());
    }
  }

  /** Uma saída seguida, com a condição que a escolheu, quando houve. */
  record ExitTaken(String id, String name,
      @Schema(nullable = true) String condition) {

    static ExitTaken of(RunEffect.ExitTaken exit) {
      return new ExitTaken(exit.id(), exit.name(), exit.condition());
    }
  }

  /** Um valor preenchido, como a trilha o mostra. */
  record Entry(String label, String text) {

    static Entry of(RunEffect.Entry entry) {
      return new Entry(entry.label(), entry.text());
    }
  }

  static SimulationEffectResponse of(RunEffect effect) {
    return switch (effect) {
      case RunEffect.ProcessStarted(String step, String name, EventDefinition.Type trigger, String eventName) ->
        ProcessStarted.at(step, name, trigger, eventName);
      case RunEffect.StepOpened(String step, String token, NodeKind kind, String name, RunStep.Waiting waiting) ->
        new StepOpened(step, token,
            kind.value(), name, SimulationValues.name(waiting));
      case RunEffect.StepResolved(String step, String name, RunEffect.ResolvedBy by, List<RunEffect.ExitTaken> exits, List<RunEffect.Entry> entries, String note) ->
        new StepResolved(step,
            name, SimulationValues.name(by),
            exits.stream().map(ExitTaken::of).toList(),
            entries.stream().map(Entry::of).toList(), note);
      case RunEffect.DecisionTaken(String step, String name, List<RunEffect.ExitTaken> exits, boolean byDefault) ->
        new DecisionTaken(step, name,
            exits.stream().map(ExitTaken::of).toList(), byDefault);
      case RunEffect.DecisionLeftToPerson(String step, String name, String reason) ->
        new DecisionLeftToPerson(step, name, reason);
      case RunEffect.ExceptionRaised(String step, String name, String exception, String exceptionName, boolean interrupting, String note, RunEffect.ResolvedBy origin) ->
        new ExceptionRaised(step, name, exception,
            exceptionName, interrupting, note, SimulationValues.name(origin));
      case RunEffect.SubprocessEntered(String step, String name, Map<String, Object> inputs) ->
        new SubprocessEntered(step, name,
            SimulationValues.values(inputs));
      case RunEffect.SubprocessFinished(String step, String name, Map<String, Object> outputs) ->
        new SubprocessFinished(step, name,
            SimulationValues.values(outputs));
      case RunEffect.MilestoneReached(String step, String name, String milestone) ->
        new MilestoneReached(step, name, milestone);
      case RunEffect.PathEnded(String step, String name, RunStep.Outcome outcome) ->
        new PathEnded(step, name,
            SimulationResponse.Outcome.of(outcome));
      case RunEffect.ProcessFinished(RunStep.Outcome outcome) ->
        new ProcessFinished(SimulationResponse.Outcome.of(outcome));
      case RunEffect.NodeProblem(String step, String name, String code, String message) ->
        new NodeProblem(step, name, code, message);
      case RunEffect.LoopPassed(String step, String name, int pass, int maxPasses, boolean exhausted) ->
        new LoopPassed(step, name, pass, maxPasses, exhausted);
      case RunEffect.CycleStopped(String step, String name, String token, int maxPasses) ->
        new CycleStopped(step, name, token, maxPasses);
      case RunEffect.ScriptStopped(String step, String name, String token, String errorCode, String reason) ->
        new ErrorUnresolved(step, name, token, errorCode, errorCode,
            SimulationValues.name(RunEffect.ErrorOrigin.ACTIVITY));
      case RunEffect.ErrorEffect error -> ofError(error);
      case RunEffect.EscalationEffect escalation -> ofEscalation(escalation);
      case RunEffect.SignalThrown(String step, String name, String signalName, Map<String, Object> values) ->
        new SignalThrown(step, name, signalName,
            SimulationValues.values(values));
      case RunEffect.SignalCaught(String step, String name, String exception, String exceptionName, String signalName, boolean interrupting) ->
        new SignalCaught(step, name, exception, exceptionName, signalName,
            interrupting);
      case RunEffect.SubscriptionOpened(String step, String token, String signalName) ->
        new SubscriptionOpened(step, token, signalName);
      case RunEffect.SubscriptionClosed(String step, String token, String signalName) ->
        new SubscriptionClosed(step, token, signalName);
      case RunEffect.ScopeTerminated(String scope, String step, String name, List<String> cancelledActivities, int cancelledSteps, int cancelledItems, int droppedArrivals) ->
        new ScopeTerminated(scope, step, name, cancelledActivities,
            cancelledSteps, cancelledItems, droppedArrivals);
      case RunEffect.EventRaceDecided(String step, String name, String winner, String winnerName, String token, List<RunEffect.LostWait> lost) ->
        new EventRaceDecided(step, name, winner, winnerName, token,
            lost.stream().map(LostWait::of).toList());
      case RunEffect.MessageEffect message -> ofMessage(message);
      case RunEffect.CorrelationEffect correlation ->
        ofCorrelation(correlation);
      case RunEffect.RepetitionEffect repetition -> ofRepetition(repetition);
      case RunEffect.BoundaryEffect boundary -> ofBoundary(boundary);
    };
  }

  private static SimulationEffectResponse ofError(
      RunEffect.ErrorEffect effect) {
    return switch (effect) {
      case RunEffect.ErrorThrown(String step, String name, String errorCode, String errorName, RunEffect.ErrorOrigin origin) ->
        new ErrorThrown(step, name, errorCode, errorName,
            SimulationValues.name(origin));
      case RunEffect.ErrorCaught(String step, String name, String exception, String exceptionName, String errorCode) ->
        new ErrorCaught(step, name, exception, exceptionName, errorCode);
      case RunEffect.ErrorUnresolved(String step, String name, String token, String errorCode, String errorName, RunEffect.ErrorOrigin origin) ->
        new ErrorUnresolved(step, name, token, errorCode, errorName,
            SimulationValues.name(origin));
      case RunEffect.ErrorPropagated(String errorCode, String errorName, Map<String, Object> values) ->
        new ErrorPropagated(errorCode, errorName,
            SimulationValues.values(values));
    };
  }

  private static SimulationEffectResponse ofEscalation(
      RunEffect.EscalationEffect effect) {
    return switch (effect) {
      case RunEffect.EscalationThrown(String step, String name, String escalationCode, String escalationName, RunEffect.EscalationOrigin origin) ->
        new EscalationThrown(step, name, escalationCode, escalationName,
            SimulationValues.name(origin));
      case RunEffect.EscalationCaught(String step, String name, String exception, String exceptionName, String escalationCode, boolean interrupting) ->
        new EscalationCaught(step, name, exception, exceptionName,
            escalationCode, interrupting);
      case RunEffect.EscalationUnresolved(String step, String name, String escalationCode, String escalationName, RunEffect.EscalationOrigin origin) ->
        new EscalationUnresolved(step, name, escalationCode, escalationName,
            SimulationValues.name(origin));
      case RunEffect.EscalationPropagated(String escalationCode, String escalationName, Map<String, Object> values) ->
        new EscalationPropagated(escalationCode, escalationName,
            SimulationValues.values(values));
    };
  }

  private static SimulationEffectResponse ofRepetition(
      RunEffect.RepetitionEffect effect) {
    return switch (effect) {
      case RunEffect.RepetitionStarted(String step, String name, StepRepetition.Mode mode, int instances) ->
        new RepetitionStarted(step, name, mode.value(), instances);
      case RunEffect.RepetitionEnded ended -> new RepetitionEnded(ended.step(),
          ended.name(), ended.mode().value(), ended.created(),
          ended.completed(), ended.terminated(), ended.ending().value());
      case RunEffect.RepetitionProblem(String step, String name, String expression, String message) ->
        new RepetitionProblem(step, name, expression, message);
      case RunEffect.RepetitionStopped stopped -> new RepetitionStopped(
          stopped.step(), stopped.name(), stopped.token(), stopped.message());
    };
  }

  private static SimulationEffectResponse ofBoundary(
      RunEffect.BoundaryEffect effect) {
    return switch (effect) {
      case RunEffect.BoundaryTimerArmed(String step, String token, String exception, String exceptionName, RunTimer timer) ->
        new BoundaryTimerArmed(step, token, exception, exceptionName,
            timer.timeDate(), timer.timeDuration(), timer.timeCycle(),
            timer.occurrence());
      case RunEffect.BoundaryTimerCarried(String step, String token, String exception, String previousToken) ->
        new BoundaryTimerCarried(step, token, exception, previousToken);
      case RunEffect.BoundaryTriggered(String step, String token, String name, String exception, String exceptionName, EventDefinition.Type trigger, boolean interrupting, List<String> cancelledActivities, int cancelledItems, Integer occurrence) ->
        new BoundaryTriggered(step, token, name, exception, exceptionName,
            trigger.value(), interrupting, cancelledActivities, cancelledItems,
            occurrence);
    };
  }

  private static SimulationEffectResponse ofCorrelation(
      RunEffect.CorrelationEffect effect) {
    return switch (effect) {
      case RunEffect.CorrelationUpdated updated -> new CorrelationUpdated(
          updated.step(), updated.name(), updated.messageName(),
          updated.key(), updated.keyName(),
          SimulationValues.name(updated.origin()));
      case RunEffect.CorrelationMismatched(String step, String name, String messageName, List<String> keys) ->
        new CorrelationMismatched(step, name, messageName, keys);
      case RunEffect.CorrelationNotEvaluated(String step, String name, String messageName, List<String> properties) ->
        new CorrelationNotEvaluated(step, name, messageName, properties);
    };
  }

  private static SimulationEffectResponse ofMessage(
      RunEffect.MessageEffect effect) {
    return switch (effect) {
      case RunEffect.MessageSent sent -> new MessageSent(sent.step(),
          sent.name(), sent.messageName(),
          SimulationValues.values(sent.values()));
      case RunEffect.MessageCaught(String step, String token, String name, String exception, String exceptionName, String messageName, boolean interrupting, List<String> cancelledActivities) ->
        new MessageCaught(step, token, name, exception, exceptionName,
            messageName, interrupting, cancelledActivities);
      case RunEffect.MessageMismatched(String step, String name, String messageName, List<String> fields) ->
        new MessageMismatched(step, name, messageName, fields);
      case RunEffect.MessageWaitOpened(String step, String token, String exception, String messageName) ->
        new MessageWaitOpened(step, token, exception, messageName);
      case RunEffect.MessageWaitClosed(String step, String token, String exception, String messageName) ->
        new MessageWaitClosed(step, token, exception, messageName);
    };
  }
}
