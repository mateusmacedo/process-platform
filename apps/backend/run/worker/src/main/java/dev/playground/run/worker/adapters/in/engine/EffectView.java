package dev.playground.run.worker.adapters.in.engine;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Um efeito de um passo do interpretador, como o workflow o manda projetar:
 * a forma serializável, no histórico do Temporal, do
 * {@code InterpreterEffect} do {@code run-core}, que a atividade monta.
 *
 * <p>
 * NOTE: a ativação é a ficha do interpretador ({@code token-<n>}) ou, no
 * marco, a espera que o workflow numera ({@code milestone-<n>}); a decisão
 * que a regra tomou sozinha não tem ativação.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({@JsonSubTypes.Type(value = EffectView.StepOpened.class,
    name = "step-opened"),
    @JsonSubTypes.Type(value = EffectView.DecisionTaken.class,
        name = "decision-taken"),
    @JsonSubTypes.Type(value = EffectView.MilestoneReached.class,
        name = "milestone-reached"),
    @JsonSubTypes.Type(value = EffectView.MilestoneSettled.class,
        name = "milestone-settled"),
    @JsonSubTypes.Type(value = EffectView.StepWithdrawn.class,
        name = "step-withdrawn"),
    @JsonSubTypes.Type(value = EffectView.Finished.class, name = "finished")})
public sealed interface EffectView {

  /** Uma etapa aberta para uma pessoa, com o formulário dela. */
  record StepOpened(String activation, String step, String stepName,
      FormView form) implements EffectView {
  }

  /** A etapa foi resolvida: pela pessoa da ativação, ou pela regra. */
  record DecisionTaken(String activation, String step, String stepName,
      List<String> exits) implements EffectView {

    public DecisionTaken {
      exits = List.copyOf(exits);
    }
  }

  record MilestoneReached(String activation, String step, String stepName,
      String milestone) implements EffectView {
  }

  /**
   * O workflow seguiu depois da resposta do {@code board} ao marco: aplicado
   * ou recusado, com a coluna e, na recusa, o motivo.
   */
  record MilestoneSettled(String activation, String milestone, String result,
      String columnId, String reason) implements EffectView {
  }

  /**
   * A etapa de uma pessoa saiu sem a decisão dela: interrompida
   * ({@code interrupted}) ou com o caminho terminado ({@code path_ended}).
   */
  record StepWithdrawn(String activation, String step, String stepName,
      String reason) implements EffectView {
  }

  /** A execução chegou ao fim, com o desfecho do Fim. */
  record Finished(String outcomeKind, String outcomeLabel)
      implements
        EffectView {
  }

  /**
   * O que a pessoa pode fazer na etapa: o tipo do nó, como ela se resolve
   * ({@code complete} ou {@code choose}), as saídas, as exceções, os campos e
   * os valores com que os campos começam, pelo id.
   *
   * <p>
   * NOTE: {@code initialValues} falta ({@code null}) na projeção pedida por um
   * workflow anterior a eles, e vira vazio.
   */
  record FormView(String kind, String resolution, List<OptionView> choices,
      List<ExceptionView> exceptions, List<FieldView> fields,
      Map<String, Object> initialValues) {

    public FormView {
      choices = List.copyOf(choices);
      exceptions = List.copyOf(exceptions);
      fields = List.copyOf(fields);
      initialValues = initialValues == null
          ? Map.of()
          : Collections.unmodifiableMap(new LinkedHashMap<>(initialValues));
    }
  }

  record OptionView(String id, String name) {
  }

  /** Uma exceção presa à etapa, com a marca de interruptiva. */
  record ExceptionView(String id, String name, boolean interrupting) {
  }

  record FieldView(String id, String label, String type, boolean required,
      List<String> options) {

    public FieldView {
      options = List.copyOf(options);
    }
  }
}
