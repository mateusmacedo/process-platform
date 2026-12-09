package dev.playground.process.adapters.in.rest;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import dev.playground.process.core.domain.model.RunEffect;
import java.util.List;
import java.util.Map;
import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.eclipse.microprofile.openapi.annotations.media.SchemaProperty;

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
 * {@code type} fixo), todos com os nomes de {@link Types}. Variante nova entra
 * no {@code @JsonSubTypes} e no {@code oneOf}. O contrato não declara o
 * {@code discriminator}: o validador do e2e (Ajv, modo estrito) recusa a
 * palavra, e o {@code type} fixo de cada variante já basta para o {@code oneOf}
 * escolher uma só.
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
    SimulationEffectResponse.NodeProblem.class})
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
    @JsonSubTypes.Type(value = SimulationEffectResponse.ProcessStarted.class,
        name = SimulationEffectResponse.Types.PROCESS_STARTED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.StepOpened.class,
        name = SimulationEffectResponse.Types.STEP_OPENED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.StepResolved.class,
        name = SimulationEffectResponse.Types.STEP_RESOLVED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.DecisionTaken.class,
        name = SimulationEffectResponse.Types.DECISION_TAKEN),
    @JsonSubTypes.Type(
        value = SimulationEffectResponse.DecisionLeftToPerson.class,
        name = SimulationEffectResponse.Types.DECISION_LEFT_TO_PERSON),
    @JsonSubTypes.Type(value = SimulationEffectResponse.ExceptionRaised.class,
        name = SimulationEffectResponse.Types.EXCEPTION_RAISED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.SubprocessEntered.class,
        name = SimulationEffectResponse.Types.SUBPROCESS_ENTERED),
    @JsonSubTypes.Type(
        value = SimulationEffectResponse.SubprocessFinished.class,
        name = SimulationEffectResponse.Types.SUBPROCESS_FINISHED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.MilestoneReached.class,
        name = SimulationEffectResponse.Types.MILESTONE_REACHED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.PathEnded.class,
        name = SimulationEffectResponse.Types.PATH_ENDED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.ProcessFinished.class,
        name = SimulationEffectResponse.Types.PROCESS_FINISHED),
    @JsonSubTypes.Type(value = SimulationEffectResponse.NodeProblem.class,
        name = SimulationEffectResponse.Types.NODE_PROBLEM)})
public sealed interface SimulationEffectResponse {
  /** Os valores do {@code type} de cada variante, no JSON e no contrato. */
  final class Types {
    static final String PROCESS_STARTED = "process-started";
    static final String STEP_OPENED = "step-opened";
    static final String STEP_RESOLVED = "step-resolved";
    static final String DECISION_TAKEN = "decision-taken";
    static final String DECISION_LEFT_TO_PERSON = "decision-left-to-person";
    static final String EXCEPTION_RAISED = "exception-raised";
    static final String SUBPROCESS_ENTERED = "subprocess-entered";
    static final String SUBPROCESS_FINISHED = "subprocess-finished";
    static final String MILESTONE_REACHED = "milestone-reached";
    static final String PATH_ENDED = "path-ended";
    static final String PROCESS_FINISHED = "process-finished";
    static final String NODE_PROBLEM = "node-problem";

    private Types() {
    }
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = Types.PROCESS_STARTED))
  record ProcessStarted() implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = Types.STEP_OPENED))
  record StepOpened(String step, String token, String kind, String name,
      @Schema(nullable = true) String waiting)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = Types.STEP_RESOLVED))
  record StepResolved(String step, String name, String by,
      List<ExitTaken> exits, List<Entry> entries,
      @Schema(nullable = true) String note)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = Types.DECISION_TAKEN))
  record DecisionTaken(String step, String name, List<ExitTaken> exits,
      boolean byDefault) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = Types.DECISION_LEFT_TO_PERSON))
  record DecisionLeftToPerson(String step, String name, String reason)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = Types.EXCEPTION_RAISED))
  record ExceptionRaised(String step, String name, String exception,
      String exceptionName, boolean interrupting,
      @Schema(nullable = true) String note)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = Types.SUBPROCESS_ENTERED))
  record SubprocessEntered(String step, String name,
      Map<String, Object> inputs) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = Types.SUBPROCESS_FINISHED))
  record SubprocessFinished(String step, String name,
      Map<String, Object> outputs) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = Types.MILESTONE_REACHED))
  record MilestoneReached(String step, String name, String milestone)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = Types.PATH_ENDED))
  record PathEnded(String step, String name,
      SimulationResponse.Outcome outcome) implements SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = Types.PROCESS_FINISHED))
  record ProcessFinished(SimulationResponse.Outcome outcome)
      implements
        SimulationEffectResponse {
  }

  @Schema(requiredProperties = "type",
      properties = @SchemaProperty(name = "type", type = SchemaType.STRING,
          constValue = Types.NODE_PROBLEM))
  record NodeProblem(String step, String name, String code, String message)
      implements
        SimulationEffectResponse {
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
      case RunEffect.ProcessStarted() -> new ProcessStarted();
      case RunEffect.StepOpened opened -> new StepOpened(opened.step(),
          opened.token(), opened.kind().value(), opened.name(),
          SimulationValues.name(opened.waiting()));
      case RunEffect.StepResolved resolved -> new StepResolved(
          resolved.step(), resolved.name(),
          SimulationValues.name(resolved.by()),
          resolved.exits().stream().map(ExitTaken::of).toList(),
          resolved.entries().stream().map(Entry::of).toList(),
          resolved.note());
      case RunEffect.DecisionTaken taken -> new DecisionTaken(taken.step(),
          taken.name(), taken.exits().stream().map(ExitTaken::of).toList(),
          taken.byDefault());
      case RunEffect.DecisionLeftToPerson left -> new DecisionLeftToPerson(
          left.step(), left.name(), left.reason());
      case RunEffect.ExceptionRaised raised -> new ExceptionRaised(
          raised.step(), raised.name(), raised.exception(),
          raised.exceptionName(), raised.interrupting(), raised.note());
      case RunEffect.SubprocessEntered entered -> new SubprocessEntered(
          entered.step(), entered.name(),
          SimulationValues.values(entered.inputs()));
      case RunEffect.SubprocessFinished finished -> new SubprocessFinished(
          finished.step(), finished.name(),
          SimulationValues.values(finished.outputs()));
      case RunEffect.MilestoneReached reached -> new MilestoneReached(
          reached.step(), reached.name(), reached.milestone());
      case RunEffect.PathEnded ended -> new PathEnded(ended.step(),
          ended.name(), SimulationResponse.Outcome.of(ended.outcome()));
      case RunEffect.ProcessFinished finished -> new ProcessFinished(
          SimulationResponse.Outcome.of(finished.outcome()));
      case RunEffect.NodeProblem problem -> new NodeProblem(problem.step(),
          problem.name(), problem.code(), problem.message());
    };
  }
}
