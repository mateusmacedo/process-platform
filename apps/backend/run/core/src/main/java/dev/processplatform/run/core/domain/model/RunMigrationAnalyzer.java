package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import dev.processplatform.process.graph.domain.model.Interpreter;
import dev.processplatform.process.graph.domain.model.InterpreterResult;
import dev.processplatform.process.graph.domain.model.ResumeEntry;
import dev.processplatform.process.graph.domain.model.RunLevel;
import dev.processplatform.process.graph.domain.model.RunMigrationData;
import dev.processplatform.process.graph.domain.model.RunRefusal;
import dev.processplatform.process.graph.domain.model.RunStep;
import dev.processplatform.process.graph.domain.model.RunStepData;
import dev.processplatform.process.graph.domain.model.StepAssignee;
import dev.processplatform.process.graph.domain.model.StepCandidates;
import dev.processplatform.run.core.domain.model.Activation.Waiting;

/**
 * Analisa uma execução pausada e diz se ela migra para a versão de destino,
 * e, se não migra, todos os motivos. Função pura: o estado das duas versões,
 * o plano e a execução chegam prontos.
 *
 * <p>
 * WHY: a posição da ficha vem do grafo de origem (pela sonda de retomada),
 * a aceitação no destino vem do mesmo interpretador que a execução nova usa,
 * e a análise junta todos os motivos, não só o primeiro, para o relatório
 * mostrar o que corrigir.
 */
public final class RunMigrationAnalyzer {

  /**
   * Os insumos da análise de uma execução, já lidos pelo chamador. Os
   * candidatos são os da tarefa aberta, no lugar do responsável, e faltam na
   * que não os usa.
   */
  public record Input(ProcessRun run, RunLevel from, RunLevel to,
      boolean targetActive, MigrationPlan plan,
      Optional<StepAssignee> assignee, Optional<StepCandidates> candidates) {

    /** A execução com a tarefa aberta que não usa candidatos. */
    public Input(ProcessRun run, RunLevel from, RunLevel to,
        boolean targetActive, MigrationPlan plan,
        Optional<StepAssignee> assignee) {
      this(run, from, to, targetActive, plan, assignee, Optional.empty());
    }
  }

  private static final Pattern TOKEN_ID = Pattern
      .compile("token-([1-9]\\d{0,8})");

  private final Interpreter interpreter;
  private final MigrationDataCheck dataCheck;

  public RunMigrationAnalyzer(Interpreter interpreter,
      MigrationDataCheck dataCheck) {
    this.interpreter = Objects.requireNonNull(interpreter, "interpreter");
    this.dataCheck = Objects.requireNonNull(dataCheck, "dataCheck");
  }

  /**
   * NOTE: a fase {@link Phase#AFTER_PAUSE} é a análise que vale para a migração
   * de fato, depois que o condutor pausou a execução.
   */
  public enum Phase {
    /** Análise prévia da pessoa: a execução pode estar ativa. */
    PREVIEW,
    /** Análise feita com a execução pausada, pelo condutor. */
    AFTER_PAUSE
  }

  public RunMigrationVerdict analyze(Input input) {
    return analyze(input, Phase.AFTER_PAUSE);
  }

  public RunMigrationVerdict analyze(Input input, Phase phase) {
    List<MigrationBlock> blocks = new ArrayList<>();
    collectRunBlocks(input.run(), phase, blocks);
    if (repetitionInProgress(input)) {
      blocks.add(MigrationBlock.REPETITION_IN_PROGRESS);
    }
    if (!blocks.isEmpty()) {
      return new RunMigrationVerdict.NotMigratable(blocks);
    }
    List<Activation> open = input.run().activations();
    if (open.size() != 1) {
      return new RunMigrationVerdict.NotMigratable(
          List.of(MigrationBlock.NOT_SINGLE_WAITING_STEP));
    }
    Activation activation = open.get(0);
    collectActivationBlocks(input, activation, phase, blocks);
    if (!blocks.isEmpty()) {
      return new RunMigrationVerdict.NotMigratable(blocks);
    }
    return migratable(input, activation);
  }

  private void collectRunBlocks(ProcessRun run, Phase phase,
      List<MigrationBlock> blocks) {
    if (phase == Phase.AFTER_PAUSE && run.lifecycle() != Lifecycle.PAUSED
        || phase == Phase.PREVIEW && !previewLifecycle(run.lifecycle())) {
      blocks.add(MigrationBlock.RUN_NOT_PAUSED);
    }
    if (run.pending().isPresent()) {
      blocks.add(MigrationBlock.REQUEST_PENDING);
    }
    boolean incidentOpen = run.incidents().stream()
        .anyMatch(incident -> incident.state() == Incident.State.OPEN);
    if (incidentOpen) {
      blocks.add(MigrationBlock.INCIDENT_OPEN);
    }
    if (run.activations().stream().anyMatch(Activation::isAdHoc)) {
      blocks.add(MigrationBlock.AD_HOC_ACTIVITY_OPEN);
    }
    if (run.parent().isPresent()) {
      blocks.add(MigrationBlock.RUN_IS_CHILD);
    }
    boolean childInProgress = run.activations().stream()
        .anyMatch(activation -> activation.waiting() == Waiting.CHILD);
    if (childInProgress) {
      blocks.add(MigrationBlock.CHILD_RUN_IN_PROGRESS);
    }
  }

  /**
   * WHY: as respostas das instâncias que já concluíram ficam só no estado do
   * interpretador, e a execução nova começaria a repetição de novo.
   */
  private static boolean repetitionInProgress(Input input) {
    return input.run().activations().stream()
        .map(activation -> input.from().stepAt(activation.step()))
        .flatMap(Optional::stream).anyMatch(RunStep::repeats);
  }

  private static boolean previewLifecycle(Lifecycle lifecycle) {
    return lifecycle == Lifecycle.ACTIVE || lifecycle == Lifecycle.PAUSED;
  }

  private void collectActivationBlocks(Input input, Activation activation,
      Phase phase, List<MigrationBlock> blocks) {
    if (activation.waiting() == Waiting.MILESTONE) {
      blocks.add(MigrationBlock.MILESTONE_OR_CAPACITY_WAIT);
    }
    if (!TOKEN_ID.matcher(activation.id().value()).matches()) {
      blocks.add(MigrationBlock.ACTIVATION_ID_INVALID);
    }
    if (phase == Phase.AFTER_PAUSE && hasResidue(input.run(), activation)) {
      blocks.add(MigrationBlock.PAUSE_GATE_RESIDUE);
    }
    String step = activation.step();
    Optional<RunStep> origin = input.from().stepAt(step);
    if (origin.isEmpty()) {
      blocks.add(MigrationBlock.STEP_UNKNOWN);
      return;
    }
    Optional<MigrationBlock> position = originBlock(input.from(), step);
    position.ifPresent(blocks::add);
    if (position.isPresent()) {
      return;
    }
    Optional<String> target = input.plan().targetOf(step);
    if (target.isEmpty()) {
      blocks.add(MigrationBlock.NODE_UNMAPPED);
      return;
    }
    collectTargetBlocks(input, origin.get(), target.get(), blocks);
  }

  private void collectTargetBlocks(Input input, RunStep origin, String target,
      List<MigrationBlock> blocks) {
    if (!input.targetActive()) {
      blocks.add(MigrationBlock.TARGET_INACTIVE);
    }
    if (MigrationResumeProbe.refusal(interpreter, input.to(), target)
        .isPresent()) {
      blocks.add(MigrationBlock.TARGET_NOT_RESUMABLE);
      return;
    }
    Optional<RunStep> destination = input.to().step(target);
    if (destination.isEmpty()) {
      blocks.add(MigrationBlock.NODE_UNMAPPED);
      return;
    }
    if (origin.waiting() != destination.get().waiting()) {
      blocks.add(MigrationBlock.SEMANTICS_DIFFER);
    }
  }

  private Optional<MigrationBlock> originBlock(RunLevel from, String step) {
    Optional<RunRefusal> refusal = MigrationResumeProbe.refusal(interpreter,
        from, step);
    if (refusal.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(switch (refusal.get().code()) {
      case "resume-inside-block" -> MigrationBlock.INSIDE_BLOCK;
      case "resume-in-parallel" -> MigrationBlock.IN_PARALLEL_BRANCH;
      case "resume-semantics" -> MigrationBlock.SEMANTICS_DIFFER;
      case "resume-kind" -> MigrationBlock.AUTOMATIC_STEP;
      default -> throw new IllegalStateException(
          "recusa de retomada não mapeada: " + refusal.get().code());
    });
  }

  private static boolean hasResidue(ProcessRun run, Activation activation) {
    Optional<StepStates> states = run.steps();
    if (states.isEmpty()) {
      return false;
    }
    return states.get().states().entrySet().stream()
        .anyMatch(entry -> entry.getValue() == StepStates.State.ACTIVE
            && !entry.getKey().equals(activation.step()));
  }

  private record Remapped(Map<String, RunMigrationData.Carried> steps,
      Map<String, List<String>> uncheckedFields, List<String> takenExits,
      Map<String, Integer> passes, List<String> warnings) {

    Map<String, RunStepData> data() {
      Map<String, RunStepData> data = new TreeMap<>();
      steps.forEach((target, step) -> data.put(target, step.data()));
      return data;
    }
  }

  private RunMigrationVerdict migratable(Input input, Activation activation) {
    Remapped remapped = remap(input);
    RunStep destination = input.to().step(input.plan().targetOf(
        activation.step()).orElseThrow()).orElseThrow();
    ResumeEntry entry = entryFor(input, activation, destination, remapped);
    if (resumeRefusal(input.to(), entry).isPresent()) {
      return new RunMigrationVerdict.NotMigratable(
          List.of(MigrationBlock.TARGET_NOT_RESUMABLE));
    }
    Optional<MigrationBlock> dataBlock = dataCheck.refusal(input.to(),
        remapped.steps());
    if (dataBlock.isPresent()) {
      return new RunMigrationVerdict.NotMigratable(List.of(dataBlock.get()));
    }
    List<TaskId> tasks = new ArrayList<>();
    if (activation.waiting() == Waiting.PERSON) {
      tasks.add(TaskId.of(input.run().id(), activation.id()));
    }
    return new RunMigrationVerdict.Migratable(entry, remapped.warnings(),
        tasks);
  }

  /**
   * A recusa que o próprio interpretador daria à entrada real da execução nova,
   * antes do ponto sem volta; a sonda com entrada fixa não vê as que dependem
   * da entrada.
   */
  private Optional<RunRefusal> resumeRefusal(RunLevel level,
      ResumeEntry entry) {
    return switch (interpreter.resume(level, entry)) {
      case InterpreterResult.Accepted accepted -> Optional.empty();
      case InterpreterResult.Refused(RunRefusal refusal) ->
        Optional.of(refusal);
    };
  }

  private Remapped remap(Input input) {
    Remapped remapped = new Remapped(new TreeMap<>(), new TreeMap<>(),
        new ArrayList<>(), new TreeMap<>(), new ArrayList<>());
    StepStates states = input.run().steps().orElse(null);
    if (states != null) {
      remapData(input, states, remapped.steps(), remapped.warnings());
      remapUncheckedFields(input, states, remapped.uncheckedFields());
      remapExits(input, states, remapped.takenExits(), remapped.warnings());
      remapPasses(input, states, remapped.passes());
    }
    return remapped;
  }

  /**
   * NOTE: as chaves de correlação seguem inteiras, com o id de cada uma; o
   * interpretador trata como sem valor a que tem outras propriedades na versão
   * de destino.
   */
  private static ResumeEntry entryFor(Input input, Activation activation,
      RunStep destination, Remapped remapped) {
    return new ResumeEntry(destination.id(), activation.id().value(),
        nextToken(activation), remapped.takenExits(), remapped.data(),
        remapped.passes(), assigneeFor(input, activation), dueFor(activation),
        destination.eventName(), remapped.uncheckedFields(),
        input.run().correlationKeys(), candidatesFor(input, activation),
        MigrationBoundaryDues.of(input, activation));
  }

  private void remapData(Input input, StepStates states,
      Map<String, RunMigrationData.Carried> steps, List<String> warnings) {
    for (Map.Entry<String, StepStates.StepData> entry : states.data()
        .entrySet()) {
      Optional<Carriage> carriage = carriageOf(input, entry.getKey());
      if (carriage.isEmpty()) {
        warnings.add("Dados da etapa " + entry.getKey()
            + " descartados: a etapa não tem correspondente no destino.");
        continue;
      }
      StepStates.StepData value = entry.getValue();
      steps.put(carriage.get().target(),
          new RunMigrationData.Carried(carriage.get().origin(),
              new RunStepData(value.values(), value.exit().orElse(null),
                  value.note().orElse(null), value.inputs())));
    }
  }

  /** Para onde vão os dados de um endereço e a etapa de onde eles vêm. */
  private record Carriage(String target, RunStep origin) {
  }

  private Optional<Carriage> carriageOf(Input input, String address) {
    Optional<RunStep> origin = input.from().step(address);
    if (origin.isEmpty()) {
      return boundaryCarriage(input, address);
    }
    return input.plan().targetOf(address)
        .map(target -> new Carriage(target, origin.get()));
  }

  /**
   * WHY: a carga que a borda captura fica no endereço dela, que não é etapa;
   * ela segue enquanto a etapa correspondente tiver a mesma borda, para as
   * expressões continuarem a lê-la.
   */
  private static Optional<Carriage> boundaryCarriage(Input input,
      String boundary) {
    for (RunStep host : input.from().steps()) {
      if (hasBoundary(host, boundary)) {
        return input.plan().targetOf(host.id())
            .flatMap(target -> input.to().step(target))
            .filter(found -> hasBoundary(found, boundary))
            .map(found -> new Carriage(boundary, host));
      }
    }
    return Optional.empty();
  }

  private static boolean hasBoundary(RunStep step, String boundary) {
    return step.boundaries().stream()
        .anyMatch(candidate -> candidate.id().equals(boundary));
  }

  private void remapUncheckedFields(Input input, StepStates states,
      Map<String, List<String>> uncheckedFields) {
    states.data().forEach((address, value) -> {
      if (!value.uncheckedFields().isEmpty()) {
        mappedAddress(input, address).ifPresent(
            target -> uncheckedFields.put(target, value.uncheckedFields()));
      }
    });
  }

  private void remapExits(Input input, StepStates states,
      List<String> takenExits, List<String> warnings) {
    for (String key : states.takenExits()) {
      int separator = key.lastIndexOf(':');
      Optional<String> target = separator < 0
          ? Optional.empty()
          : mappedAddress(input, key.substring(0, separator));
      if (target.isEmpty()) {
        warnings.add("Saída " + key
            + " descartada: a etapa não tem correspondente no destino.");
        continue;
      }
      takenExits.add(target.get() + key.substring(separator));
    }
  }

  private void remapPasses(Input input, StepStates states,
      Map<String, Integer> passes) {
    states.progress().forEach((address, progress) -> mappedAddress(input,
        address).ifPresent(target -> passes.put(target, progress.done())));
  }

  private Optional<String> mappedAddress(Input input, String address) {
    if (input.from().step(address).isEmpty()) {
      return Optional.empty();
    }
    return input.plan().targetOf(address);
  }

  /**
   * WHY: o id da ficha já foi conferido em {@code collectActivationBlocks},
   * então só chega aqui com o formato {@code token-N}.
   */
  private static int nextToken(Activation activation) {
    Matcher matcher = TOKEN_ID.matcher(activation.id().value());
    matcher.matches();
    return Integer.parseInt(matcher.group(1)) + 1;
  }

  private static StepAssignee assigneeFor(Input input, Activation activation) {
    if (activation.waiting() != Waiting.PERSON) {
      return null;
    }
    return input.assignee().orElse(null);
  }

  private static StepCandidates candidatesFor(Input input,
      Activation activation) {
    return activation.waiting() == Waiting.PERSON
        ? input.candidates().orElse(null)
        : null;
  }

  private static Instant dueFor(Activation activation) {
    return activation.dueAt().orElse(null);
  }
}
