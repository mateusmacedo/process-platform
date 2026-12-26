package dev.processplatform.process.adapters.in.rest;

import java.util.List;
import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.process.graph.domain.model.CandidateLookup;
import dev.processplatform.process.graph.domain.model.Duration;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.process.graph.domain.model.RunOpenStep;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunTimer;
import dev.processplatform.process.graph.domain.model.StepCandidate;
import dev.processplatform.process.graph.domain.model.StepField;
import dev.processplatform.process.graph.domain.model.StepInstance;

/**
 * Uma ficha da execução em andamento, com a etapa em que ela está e o que dá
 * para fazer ali: é o que o painel mostra para a pessoa agir.
 *
 * <p>
 * NOTE: {@code within} são os nomes dos subprocessos que contêm a etapa, do
 * mais externo ao mais próximo. A ficha em espera numa junção ({@code state}
 * {@code waiting}) não tem ação, e a de escopo ({@code scope}) só aceita
 * exceção; nelas {@code waiting} e {@code resolution} ficam {@code null}.
 * Os prazos são relativos à chegada da ficha. {@code item} só existe na
 * ficha de item de um "para cada". {@code candidates} diz quem receberia a
 * tarefa e fica {@code null} na etapa que não os usa; o responsável do cartão
 * ({@code card-assignee}) vem sem id, porque a simulação não tem cartão.
 * {@code repetition}, qual instância é e de quantas, só existe na etapa que se
 * repete. {@code boundaryTimers} são os relógios das bordas que estão
 * correndo: a pessoa não os aciona, e a simulação os vence com o acontecimento
 * de prazo da borda.
 */
public record SimulationOpenStepResponse(String token, String step,
    String kind, String name, List<String> within, String state,
    @Schema(nullable = true) String waiting,
    @Schema(nullable = true) String resolution, List<Choice> choices,
    boolean multiple, List<Boundary> exceptions, List<Field> fields,
    Map<String, Object> initialValues, @Schema(nullable = true) String role,
    Times times, @Schema(nullable = true) Item item,
    @Schema(nullable = true) List<Candidate> candidates,
    @Schema(nullable = true) Instance repetition,
    List<BoundaryTimer> boundaryTimers) {

  /**
   * Quem pode assumir a tarefa: o tipo e o id. {@code lookup} só existe no
   * candidato que a execução acha no diretório; a simulação não o consulta.
   */
  public record Candidate(String kind, @Schema(nullable = true) String id,
      @JsonInclude(JsonInclude.Include.NON_NULL) DirectoryLookup lookup) {

    static Candidate of(CandidateLookup found) {
      StepCandidate drawn = found.candidate();
      return new Candidate(drawn.kind().value(), drawn.id(),
          drawn.hasFixedId() ? null : DirectoryLookup.of(found));
    }
  }

  /**
   * O que a execução perguntaria ao diretório: a expressão que diz quem é, com
   * os valores que ela deu ({@code values}), a pessoa cuja unidade recorta o
   * candidato ({@code sameUnitAs}) e, quando uma expressão não serviu, o
   * motivo ({@code problem}): {@code expression_failed},
   * {@code invalid_result} ou {@code over_limit}.
   */
  public record DirectoryLookup(
      @Schema(nullable = true) String expression, List<String> values,
      @Schema(nullable = true) String sameUnitAs,
      @Schema(nullable = true) String problem) {

    static DirectoryLookup of(CandidateLookup found) {
      return new DirectoryLookup(found.candidate().expression(),
          found.values(), found.sameUnitAs(),
          found.problem() == null ? null : found.problem().value());
    }
  }

  /**
   * O item do "para cada" que a ficha conclui: a posição na lista da fonte,
   * a partir de zero, e o valor (texto ou número).
   */
  public record Item(int index, Object value) {

    static Item of(RunOpenStep.Item item) {
      return item == null
          ? null
          : new Item(item.index(), SimulationValues.value(item.value()));
    }
  }

  /**
   * A instância da etapa que se repete, contada a partir de um; {@code item} é
   * o valor ou a linha dela, só na origem por lista.
   */
  public record Instance(String mode, int loopCounter, int instancesToGenerate,
      @Schema(nullable = true) Object item) {

    static Instance of(StepInstance instance) {
      return instance == null
          ? null
          : new Instance(instance.mode().value(), instance.loopCounter(),
              instance.instancesToGenerate(),
              SimulationValues.value(instance.item()));
    }
  }

  /** Uma saída que a escolha aceita, com o nome da tela. */
  public record Choice(String id, String name) {
  }

  /** Uma exceção presa à etapa. */
  public record Boundary(String id, String name, String trigger,
      boolean interrupting, @Schema(nullable = true) Span timeout) {
  }

  /**
   * O relógio armado de uma borda, com a expressão já calculada: a data, a
   * duração ou a repetição, em ISO 8601. Na repetição, {@code occurrence} é o
   * número da ocorrência que ele espera.
   */
  public record BoundaryTimer(String id, String name, boolean interrupting,
      @Schema(nullable = true) String timeDate,
      @Schema(nullable = true) String timeDuration,
      @Schema(nullable = true) String timeCycle,
      @Schema(nullable = true) Integer occurrence) {

    static BoundaryTimer of(RunOpenStep.BoundaryTimer armed) {
      return new BoundaryTimer(armed.exception(), armed.name(),
          armed.interrupting(), armed.timer().timeDate(),
          armed.timer().timeDuration(), armed.timer().timeCycle(),
          armed.timer().occurrence());
    }
  }

  /**
   * Um campo a preencher; {@code options} só existe na lista de opções
   * ({@code choice}), {@code itemType}, o tipo dos itens, só na lista
   * ({@code list}), e {@code visibleWhen}, a regra que mostra o campo, só no
   * campo que tem uma. A regra lê as respostas pela {@code key} de cada campo.
   * {@code fields}, os subcampos que cada linha repete, só existe no grupo
   * ({@code group}), e {@code file}, o que o campo aceita, só no de arquivo.
   * {@code unchecked} vem verdadeiro no campo conferido por API: a simulação
   * não chama a API (ADR 0054).
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record Field(String id, String label, String type, boolean required,
      String key, List<String> options,
      @Schema(enumeration = {
          "text", "number", "date"}) String itemType,
      String visibleWhen, List<Field> fields, FileLimits file,
      Boolean unchecked) {
  }

  /** Os tipos do catálogo e o tamanho máximo, em bytes (ADR 0053). */
  public record FileLimits(List<String> types, int maxBytes) {

    static FileLimits of(FileRules rules) {
      return rules == null
          ? null
          : new FileLimits(rules.types(), rules.maxBytes());
    }
  }

  public record Span(long amount, String unit) {

    static Span of(Duration duration) {
      return duration == null
          ? null
          : new Span(Math.round(duration.amount()), duration.unit());
    }
  }

  /**
   * Os prazos da etapa; os que ela não tem ficam {@code null}. {@code timer} é
   * o tempo da definição de evento da etapa, no lugar da duração e da data.
   */
  public record Times(@Schema(nullable = true) Span dueIn,
      @Schema(nullable = true) Span deadline,
      @Schema(nullable = true) Span duration,
      @Schema(nullable = true) String until,
      @Schema(nullable = true) FlowTimer timer) {

    static Times of(RunOpenStep.Times times) {
      return new Times(Span.of(times.dueIn()), Span.of(times.deadline()),
          Span.of(times.duration()), times.until(),
          FlowTimer.of(times.timer()));
    }
  }

  /**
   * O tempo que a etapa espera no meio do fluxo, com a expressão já calculada:
   * a data, a duração ou a repetição, em ISO 8601. A repetição vence uma vez,
   * na próxima ocorrência.
   */
  public record FlowTimer(@Schema(nullable = true) String timeDate,
      @Schema(nullable = true) String timeDuration,
      @Schema(nullable = true) String timeCycle) {

    static FlowTimer of(RunTimer timer) {
      return timer == null
          ? null
          : new FlowTimer(timer.timeDate(), timer.timeDuration(),
              timer.timeCycle());
    }
  }

  /** {@code candidates} falta na etapa que não os usa. */
  static SimulationOpenStepResponse of(RunOpenStep step,
      List<CandidateLookup> candidates) {
    return new SimulationOpenStepResponse(step.token(), step.step(),
        step.kind().value(), step.name(), step.within(),
        SimulationValues.name(step.state()),
        SimulationValues.name(step.waiting()),
        SimulationValues.name(step.resolution()),
        step.choices().stream()
            .map(choice -> new Choice(choice.id(), choice.name())).toList(),
        step.multiple(),
        step.exceptions().stream().map(SimulationOpenStepResponse::boundary)
            .toList(),
        step.fields().stream().map(SimulationOpenStepResponse::field)
            .toList(),
        SimulationValues.values(step.initialValues()), step.role(),
        Times.of(step.times()), Item.of(step.item()),
        candidates == null
            ? null
            : candidates.stream().map(Candidate::of).toList(),
        Instance.of(step.repetition()),
        step.boundaryTimers().stream().map(BoundaryTimer::of).toList());
  }

  private static Boundary boundary(RunStep.Boundary boundary) {
    return new Boundary(boundary.id(), boundary.name(), boundary.trigger(),
        boundary.interrupting(), Span.of(boundary.timeout()));
  }

  private static Field field(StepField field) {
    List<Field> subfields = field.isGroup()
        ? field.subfields().stream().map(SimulationOpenStepResponse::field)
            .toList()
        : null;
    return new Field(field.id(), field.label(), field.type(),
        field.required(), field.key(), field.options(), field.itemType(),
        field.visibleWhen(), subfields, FileLimits.of(field.file()),
        field.hasCheck() ? Boolean.TRUE : null);
  }
}
