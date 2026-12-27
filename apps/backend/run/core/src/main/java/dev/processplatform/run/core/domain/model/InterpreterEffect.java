package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.RepetitionEnding;
import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.process.graph.domain.model.StepRepetition;

/**
 * O que o workflow manda projetar depois de um passo do interpretador, já na
 * língua da execução: a etapa aberta para uma pessoa, o temporizador que
 * passou a esperar o relógio, a espera por evento que passou a esperar um
 * sinal, a decisão tomada, a etapa que saiu sem decisão, o marco alcançado,
 * o marco resolvido, o incidente aberto, resolvido ou retirado, a execução
 * filha iniciada e fechada, a atividade iniciada e concluída pelo worker, a
 * compensação aberta e concluída, os sinais escutados, lançados e capturados,
 * as mensagens esperadas, enviadas e recebidas, o nível que um Fim de término
 * encerrou e o fim.
 *
 * <p>
 * NOTE: {@code step} é o endereço da etapa no desenho e {@code stepName} o
 * nome na tela. A decisão tomada por uma pessoa fecha a ativação dela; a que
 * a regra tomou sozinha não tem ativação.
 */
public sealed interface InterpreterEffect {

  /** O valor gravado de quem veio da filha, no erro e na escalação. */
  String CHILD_RUN = "child";

  /**
   * NOTE: {@code assignee} é o responsável já resolvido, e falta quando a
   * tarefa é de qualquer membro com a permissão; {@code dueAt} é o instante
   * em que ela vence, e falta quando a etapa não tem prazo.
   * {@code candidates} valem no lugar do responsável, e faltam quando a etapa
   * não os usa; vazios, a tarefa é de ninguém.
   */
  record StepOpened(ActivationId activation, String step, String stepName,
      TaskForm form, Optional<TaskAssignee> assignee, Optional<Instant> dueAt,
      Optional<TaskCandidates> candidates) implements InterpreterEffect {

    /** A etapa que não usa candidatos. */
    public StepOpened(ActivationId activation, String step, String stepName,
        TaskForm form, Optional<TaskAssignee> assignee,
        Optional<Instant> dueAt) {
      this(activation, step, stepName, form, assignee, dueAt,
          Optional.empty());
    }

    public StepOpened {
      requireActivation(activation);
      requireStep(step, stepName);
      Objects.requireNonNull(form, "form");
      Objects.requireNonNull(assignee, "assignee");
      requireDueAt(dueAt);
      Objects.requireNonNull(candidates, "candidates");
    }
  }

  /**
   * O temporizador passou a esperar o relógio, sem tarefa, até {@code dueAt}
   * (ADR 0043); o vencimento chega como a decisão da ativação dele.
   */
  record TimerStarted(ActivationId activation, String step, String stepName,
      Instant dueAt) implements InterpreterEffect {

    public TimerStarted {
      requireActivation(activation);
      requireStep(step, stepName);
      requireDueAt(dueAt);
    }
  }

  /**
   * A espera por evento passou a esperar um sinal, sem tarefa (ADR 0043), com
   * o evento aguardado, que falta quando o desenho não o define, e o instante
   * em que vence, que falta sem prazo; a entrega e o vencimento chegam como a
   * decisão da ativação dela.
   */
  record SignalWaitStarted(ActivationId activation, String step,
      String stepName, Optional<String> eventName, Optional<Instant> dueAt)
      implements
        InterpreterEffect {

    public SignalWaitStarted {
      requireActivation(activation);
      requireStep(step, stepName);
      eventName = Texts.optional(eventName);
      requireDueAt(dueAt);
    }
  }

  /**
   * A etapa seguiu pelas saídas. {@code firing} são os instantes do relógio que
   * a decidiu, e falta na que outra coisa decidiu.
   */
  record DecisionTaken(Optional<ActivationId> activation, String step,
      String stepName, List<String> exits, Optional<TimerFiring> firing)
      implements
        InterpreterEffect {

    public DecisionTaken {
      requireActivation(activation);
      requireStep(step, stepName);
      exits = List.copyOf(exits);
      Objects.requireNonNull(firing, "firing");
    }

    /** A decisão que não veio do relógio. */
    public DecisionTaken(Optional<ActivationId> activation, String step,
        String stepName, List<String> exits) {
      this(activation, step, stepName, exits, Optional.empty());
    }
  }

  record MilestoneReached(ActivationId activation, String step,
      String stepName, String milestone) implements InterpreterEffect {

    public MilestoneReached {
      requireActivation(activation);
      requireStep(step, stepName);
      Texts.require(milestone, "a chave do marco");
    }
  }

  /** O workflow seguiu depois da resposta do {@code board} ao marco. */
  record MilestoneSettled(ActivationId activation, MilestoneResult answer)
      implements
        InterpreterEffect {

    public MilestoneSettled {
      requireActivation(activation);
      Objects.requireNonNull(answer, "answer");
    }
  }

  /**
   * A etapa de uma pessoa, o temporizador ou a espera por sinal saiu sem a
   * decisão dela: uma exceção interruptiva ou o prazo de uma exceção a
   * interrompeu, o caminho dela terminou, o prazo da própria tarefa venceu, um
   * Fim de término encerrou o nível dela, na tarefa avulsa, quem conduz a
   * execução a cancelou, na etapa que se repete, a condição de conclusão valeu
   * com esta instância aberta ou, na espera depois de um gateway de eventos,
   * outro evento aconteceu primeiro.
   */
  record StepWithdrawn(ActivationId activation, String step, String stepName,
      Reason reason) implements InterpreterEffect {

    public enum Reason {
      INTERRUPTED("interrupted"),
      PATH_ENDED("path_ended"),
      EXPIRED("expired"),
      TERMINATED("terminated"),
      CANCELLED("cancelled"),
      COMPLETION_CONDITION("completion_condition"),
      EVENT_RACE_LOST("event_race_lost");

      private final String value;

      Reason(String value) {
        this.value = value;
      }

      public String value() {
        return value;
      }
    }

    public StepWithdrawn {
      requireActivation(activation);
      requireStep(step, stepName);
      Objects.requireNonNull(reason, "reason");
    }
  }

  /**
   * A etapa parou e espera uma pessoa resolver (ADR 0043), na mesma
   * ativação: tarefa vencida, vaga vencida, atividade com falha ou efeito
   * incerto (ADR 0044) ou erro sem captura. {@code acceptsFailure} diz que o
   * efeito incerto pode ser registrado como falha.
   */
  record IncidentOpened(IncidentId incident, ActivationId activation,
      String step, String stepName, Incident.Cause cause,
      Optional<String> milestone, Optional<TaskForm> form,
      Optional<Incident.Detail> detail, boolean acceptsFailure)
      implements
        InterpreterEffect {

    public IncidentOpened {
      requireIncident(incident);
      requireActivation(activation);
      requireStep(step, stepName);
      Objects.requireNonNull(cause, "cause");
      milestone = Texts.optional(milestone);
      Objects.requireNonNull(form, "form");
      Objects.requireNonNull(detail, "detail");
    }

    /** O incidente que não aceita ser registrado como falha. */
    public IncidentOpened(IncidentId incident, ActivationId activation,
        String step, String stepName, Incident.Cause cause,
        Optional<String> milestone, Optional<TaskForm> form,
        Optional<Incident.Detail> detail) {
      this(incident, activation, step, stepName, cause, milestone, form,
          detail, false);
    }

    /** O incidente que não vem da atividade, sem o motivo da falha. */
    public IncidentOpened(IncidentId incident, ActivationId activation,
        String step, String stepName, Incident.Cause cause,
        Optional<String> milestone, Optional<TaskForm> form) {
      this(incident, activation, step, stepName, cause, milestone, form,
          Optional.empty());
    }
  }

  /** O motor aplicou a resolução do incidente, que sai da execução. */
  record IncidentResolved(IncidentId incident, ActivationId activation,
      ResolutionKind kind) implements InterpreterEffect {

    public IncidentResolved {
      requireIncident(incident);
      requireActivation(activation);
      Objects.requireNonNull(kind, "kind");
    }
  }

  /**
   * A etapa do incidente aberto saiu por outro caminho, sem resolução:
   * interrompida ou com o caminho terminado.
   */
  record IncidentWithdrawn(IncidentId incident, ActivationId activation,
      StepWithdrawn.Reason reason) implements InterpreterEffect {

    public IncidentWithdrawn {
      requireIncident(incident);
      requireActivation(activation);
      Objects.requireNonNull(reason, "reason");
    }
  }

  /**
   * A etapa de subprocesso iniciou a execução filha da versão chamada
   * (ADR 0043) e passa a esperá-la, na mesma ativação.
   */
  record ChildStarted(ActivationId activation, String step, String stepName,
      RunId child, ProcessRef process) implements InterpreterEffect {

    public ChildStarted {
      requireActivation(activation);
      requireStep(step, stepName);
      requireChild(child);
      Objects.requireNonNull(process, "process");
    }
  }

  /**
   * A execução filha que a etapa esperava fechou, concluída, cancelada ou
   * com falha (ADR 0043); a ativação deixa de esperá-la.
   */
  record ChildClosed(ActivationId activation, RunId child,
      Closing.Cause cause) implements InterpreterEffect {

    public ChildClosed {
      requireActivation(activation);
      requireChild(child);
      Objects.requireNonNull(cause, "cause");
    }
  }

  /**
   * A etapa passou a esperar a atividade do catálogo que o worker executa
   * (ADR 0044), na mesma ativação: o nome versionado da atividade
   * ({@code http.request.v1}), o título dela, o nome da conexão e a chave do
   * efeito da tentativa ({@code <workspace>/<execução>/<ativação>/<n>}).
   */
  record ActivityStarted(ActivationId activation, String step,
      String stepName, String activityType, String activityTitle,
      String connectionName, String effectKey) implements InterpreterEffect {

    public ActivityStarted {
      requireActivation(activation);
      requireStep(step, stepName);
      Texts.require(activityType, "a atividade");
      Texts.require(activityTitle, "o título da atividade");
      Texts.require(connectionName, "o nome da conexão");
      Texts.require(effectKey, "a chave do efeito");
    }
  }

  /**
   * O worker concluiu a atividade (ADR 0044), com o resumo do efeito
   * ({@code HTTP 201}); a ativação deixa de esperá-la.
   */
  record ActivityCompleted(ActivationId activation, String summary)
      implements
        InterpreterEffect {

    public ActivityCompleted {
      requireActivation(activation);
      Texts.require(summary, "o resumo do efeito");
    }
  }

  /**
   * A execução cancelada abriu a tarefa que desfaz uma etapa concluída
   * (ADR 0043): o endereço e o nome da etapa original, o formulário da
   * tarefa (só concluir, com o que desfazer como descrição) e quem desfaz, já
   * resolvido, que falta quando a tarefa é de qualquer membro.
   */
  record CompensationStarted(ActivationId activation, String compensationOf,
      String stepName, TaskForm form, Optional<TaskAssignee> assignee)
      implements
        InterpreterEffect {

    public CompensationStarted {
      requireActivation(activation);
      requireStep(compensationOf, stepName);
      Objects.requireNonNull(form, "form");
      Objects.requireNonNull(assignee, "assignee");
    }
  }

  /**
   * A tarefa de compensação foi concluída por uma pessoa (ADR 0043); a
   * ativação sai da execução.
   */
  record CompensationCompleted(ActivationId activation, String compensationOf)
      implements
        InterpreterEffect {

    public CompensationCompleted {
      requireActivation(activation);
      Texts.require(compensationOf, "a etapa desfeita");
    }
  }

  /** Quem lançou o erro: o evento do processo, a atividade ou a filha. */
  enum ErrorOrigin {
    EVENT("event"),
    ACTIVITY("activity"),
    CHILD(CHILD_RUN);

    private final String value;

    ErrorOrigin(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  /** O que o passo fez com os erros do processo. */
  sealed interface ErrorEffect extends InterpreterEffect {
  }

  /**
   * A etapa lançou o erro do processo, pelo Fim de erro ou pela falha
   * definitiva da atividade, ou o recebeu da filha.
   */
  record ErrorThrown(String step, String stepName, Optional<String> errorCode,
      String errorName, ErrorOrigin origin) implements ErrorEffect {

    public ErrorThrown {
      requireStep(step, stepName);
      errorCode = Texts.optional(errorCode);
      Texts.require(errorName, "o nome do erro");
      requireOrigin(origin);
    }
  }

  /**
   * A exceção de erro da borda da etapa capturou o erro lançado;
   * {@code anyCode} diz se ela aceita qualquer código.
   */
  record ErrorCaught(String step, String stepName, String exception,
      String exceptionName, Optional<String> errorCode, boolean anyCode)
      implements
        ErrorEffect {

    public ErrorCaught {
      requireStep(step, stepName);
      requireStep(exception, exceptionName);
      errorCode = Texts.optional(errorCode);
    }
  }

  /**
   * O erro não teve captura na execução filha, que termina e o entrega à
   * execução que a chamou.
   */
  record ErrorPropagated(Optional<String> errorCode, String errorName)
      implements
        ErrorEffect {

    public ErrorPropagated {
      errorCode = Texts.optional(errorCode);
      Texts.require(errorName, "o nome do erro");
    }
  }

  /** Quem lançou a escalação: o evento do processo ou a filha. */
  enum EscalationOrigin {
    EVENT("event"),
    CHILD(CHILD_RUN);

    private final String value;

    EscalationOrigin(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  /** O que o passo fez com as escalações do processo. */
  sealed interface EscalationEffect extends InterpreterEffect {
  }

  /** A etapa lançou a escalação, ou a recebeu da filha. */
  record EscalationThrown(String step, String stepName,
      Optional<String> escalationCode, String escalationName,
      EscalationOrigin origin) implements EscalationEffect {

    public EscalationThrown {
      requireStep(step, stepName);
      escalationCode = Texts.optional(escalationCode);
      requireEscalationName(escalationName);
      requireOrigin(origin);
    }
  }

  /**
   * A exceção da borda da etapa capturou a escalação;
   * {@code interrupting} diz se a atividade saiu, e {@code anyCode}, se ela
   * aceita qualquer código.
   */
  record EscalationCaught(String step, String stepName, String exception,
      String exceptionName, Optional<String> escalationCode,
      boolean interrupting, boolean anyCode) implements EscalationEffect {

    public EscalationCaught {
      requireStep(step, stepName);
      requireStep(exception, exceptionName);
      escalationCode = Texts.optional(escalationCode);
    }
  }

  /** A escalação que ninguém capturou; o caminho que a lançou segue. */
  record EscalationUnresolved(String step, String stepName,
      Optional<String> escalationCode, String escalationName,
      EscalationOrigin origin) implements EscalationEffect {

    public EscalationUnresolved {
      requireStep(step, stepName);
      escalationCode = Texts.optional(escalationCode);
      requireEscalationName(escalationName);
      requireOrigin(origin);
    }
  }

  /**
   * A escalação sem captura na execução filha, que segue: ela é entregue à
   * execução que a chamou.
   */
  record EscalationPropagated(Optional<String> escalationCode,
      String escalationName) implements EscalationEffect {

    public EscalationPropagated {
      escalationCode = Texts.optional(escalationCode);
      requireEscalationName(escalationName);
    }
  }

  /** Quem escuta sinais na execução depois do passo, todos. */
  record SignalListeners(List<SignalListener> listeners)
      implements
        InterpreterEffect {

    public SignalListeners {
      listeners = List.copyOf(listeners);
    }
  }

  /** A etapa lançou o sinal, que outras execuções podem escutar. */
  record SignalThrown(String step, String stepName, String signalName,
      Map<String, Object> values) implements InterpreterEffect {

    public SignalThrown {
      requireStep(step, stepName);
      Texts.require(signalName, "o nome do sinal");
      values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }
  }

  /** O que faltou aos candidatos da tarefa que acabou de abrir. */
  record CandidatesUnresolved(ActivationId activation, String step,
      String stepName, List<CandidateGap> gaps) implements InterpreterEffect {

    public CandidatesUnresolved {
      Objects.requireNonNull(activation, "activation");
      requireStep(step, stepName);
      gaps = List.copyOf(gaps);
    }
  }

  /**
   * A borda da etapa capturou o sinal; {@code interrupting} diz se a
   * atividade saiu.
   */
  record SignalCaught(String step, String stepName, String exception,
      String exceptionName, String signalName, boolean interrupting)
      implements
        InterpreterEffect {

    public SignalCaught {
      requireStep(step, stepName);
      requireStep(exception, exceptionName);
      Texts.require(signalName, "o nome do sinal");
    }
  }

  /** O que o passo fez com as mensagens do processo. */
  sealed interface MessageEffect extends InterpreterEffect {
  }

  /**
   * A etapa passou a esperar uma mensagem declarada, sem tarefa: a espera por
   * evento, que pode ter mais de uma definição e prazo, ou a tarefa de
   * recebimento.
   */
  record MessageWaitStarted(ActivationId activation, String step,
      String stepName, List<String> messageNames, Optional<Instant> dueAt)
      implements
        MessageEffect {

    public MessageWaitStarted {
      requireActivation(activation);
      requireStep(step, stepName);
      messageNames = List.copyOf(messageNames);
      if (messageNames.isEmpty()) {
        throw new IllegalArgumentException(
            "a espera de mensagem precisa de ao menos uma mensagem");
      }
      requireDueAt(dueAt);
    }
  }

  /** Quem espera mensagens na execução depois do passo, todos. */
  record MessageListeners(List<MessageListener> listeners)
      implements
        MessageEffect {

    public MessageListeners {
      listeners = List.copyOf(listeners);
    }
  }

  /** O valor de cada chave de correlação da execução depois do passo. */
  record CorrelationKeys(List<RunKeyValue> keys) implements MessageEffect {

    public CorrelationKeys {
      keys = List.copyOf(keys);
    }
  }

  /**
   * A etapa enviou a mensagem, para fora desta execução; {@code retention} é o
   * prazo declarado em que ela fica guardada sem ninguém a esperar.
   */
  record MessageSent(String step, String stepName, String messageName,
      Map<String, Object> values, Optional<String> retention)
      implements
        MessageEffect {

    public MessageSent {
      requireStep(step, stepName);
      requireMessageName(messageName);
      values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
      Objects.requireNonNull(retention, "retention");
    }

    /** O envio da mensagem que não é guardada. */
    public MessageSent(String step, String stepName, String messageName,
        Map<String, Object> values) {
      this(step, stepName, messageName, values, Optional.empty());
    }
  }

  /**
   * A borda da etapa recebeu a mensagem; {@code interrupting} diz se a
   * atividade saiu.
   */
  record MessageCaught(String step, String stepName, String exception,
      String exceptionName, String messageName, boolean interrupting)
      implements
        MessageEffect {

    public MessageCaught {
      requireStep(step, stepName);
      requireStep(exception, exceptionName);
      requireMessageName(messageName);
    }
  }

  /** O que o passo fez com os eventos de borda das atividades. */
  sealed interface BoundaryEffect extends InterpreterEffect {
  }

  /** As bordas que escutam por uma atividade ativa depois do passo, todas. */
  record BoundariesArmed(List<ArmedBoundary> boundaries)
      implements
        BoundaryEffect {

    public BoundariesArmed {
      boundaries = List.copyOf(boundaries);
    }
  }

  /**
   * O gatilho da borda aconteceu sem ninguém a acionar, com os instantes do
   * relógio; {@code cancelledItems} é quantos itens do "para cada" a borda que
   * interrompe deixou sem terminar.
   */
  record BoundaryTriggered(String step, String stepName, BoundaryRef boundary,
      boolean interrupting, BoundaryFiring firing, int cancelledItems)
      implements
        BoundaryEffect {

    public BoundaryTriggered {
      requireStep(step, stepName);
      Objects.requireNonNull(boundary, "boundary");
      Objects.requireNonNull(firing, "firing");
    }
  }

  /**
   * A borda que interrompe ou o Fim de término cancelou a atividade que o
   * worker executava: o efeito dela fora da plataforma pode ter ocorrido.
   *
   * <p>
   * NOTE: a mensagem só existe na borda que recebeu uma; sem a borda e sem o Fim
   * de término, a projeção é de um histórico anterior às bordas.
   */
  record ActivityCancelled(ActivationId activation, String step,
      String stepName, String activityTitle, Optional<String> messageName,
      Optional<BoundaryRef> boundary, Optional<Termination> termination)
      implements
        BoundaryEffect {

    public ActivityCancelled {
      requireActivation(activation);
      requireStep(step, stepName);
      Texts.require(activityTitle, "o título da atividade");
      Objects.requireNonNull(messageName, "messageName");
      Objects.requireNonNull(boundary, "boundary");
      Objects.requireNonNull(termination, "termination");
    }

    /** A atividade que uma borda cancelou. */
    public ActivityCancelled(ActivationId activation, String step,
        String stepName, String activityTitle, Optional<String> messageName,
        Optional<BoundaryRef> boundary) {
      this(activation, step, stepName, activityTitle, messageName, boundary,
          Optional.empty());
    }
  }

  /**
   * Como a execução começou e que caminho um evento abriu: o Início usado, as
   * entradas da chamada e a corrida decidida.
   */
  sealed interface RouteEffect extends InterpreterEffect {
  }

  /** A execução começou num Início escolhido ou no de um evento. */
  record RunStartTaken(StartTaken start) implements RouteEffect {

    public RunStartTaken {
      Objects.requireNonNull(start, "start");
    }
  }

  /** A filha começou com as entradas da chamada, pelo nome de cada uma. */
  record InputsReceived(List<String> names) implements RouteEffect {

    public InputsReceived {
      names = List.copyOf(names);
    }
  }

  /** O primeiro evento de um gateway decidiu o caminho e fechou os outros. */
  record EventRaceDecided(EventRace race) implements RouteEffect {

    public EventRaceDecided {
      Objects.requireNonNull(race, "race");
    }
  }

  /** O que o passo fez com a repetição de uma etapa. */
  sealed interface RepetitionEffect extends InterpreterEffect {
  }

  /** A etapa começou a se repetir, com quantas instâncias a origem deu. */
  record RepetitionStarted(String step, String stepName,
      StepRepetition.Mode mode, int instancesToGenerate)
      implements
        RepetitionEffect {

    public RepetitionStarted {
      requireStep(step, stepName);
      Objects.requireNonNull(mode, "mode");
    }
  }

  /**
   * A repetição da etapa acabou: quantas instâncias abriram, quantas concluíram
   * e quantas terminaram sem concluir, e por quê.
   */
  record RepetitionEnded(String step, String stepName,
      StepRepetition.Mode mode, int created, int completed, int terminated,
      RepetitionEnding ending) implements RepetitionEffect {

    public RepetitionEnded {
      requireStep(step, stepName);
      Objects.requireNonNull(mode, "mode");
      Objects.requireNonNull(ending, "ending");
    }
  }

  /** A expressão da repetição não se calculou, e a repetição seguiu. */
  record RepetitionProblem(String step, String stepName, String expression,
      String message) implements RepetitionEffect {

    public RepetitionProblem {
      requireStep(step, stepName);
      Texts.require(expression, "a expressão da repetição");
      Texts.require(message, "o motivo da repetição");
    }
  }

  /** Um Fim de término encerrou o nível dele, com o que deixou sem terminar. */
  record ScopeTerminated(Termination by, TerminatedScope scope)
      implements
        InterpreterEffect {

    public ScopeTerminated {
      Objects.requireNonNull(by, "by");
      Objects.requireNonNull(scope, "scope");
    }
  }

  /**
   * Não sobrou ficha: a execução chegou ao fim com o desfecho. O Fim de término
   * falta quando os caminhos acabaram sozinhos.
   */
  record Finished(Outcome outcome, Optional<Termination> termination)
      implements
        InterpreterEffect {

    public Finished {
      Objects.requireNonNull(outcome, "outcome");
      Objects.requireNonNull(termination, "termination");
    }

    /** O fim em que os caminhos acabaram sozinhos. */
    public Finished(Outcome outcome) {
      this(outcome, Optional.empty());
    }
  }

  private static void requireActivation(Object activation) {
    Objects.requireNonNull(activation, "activation");
  }

  private static void requireDueAt(Object dueAt) {
    Objects.requireNonNull(dueAt, "dueAt");
  }

  private static void requireIncident(IncidentId incident) {
    Objects.requireNonNull(incident, "incident");
  }

  private static void requireChild(RunId child) {
    Objects.requireNonNull(child, "child");
  }

  private static void requireOrigin(Object origin) {
    Objects.requireNonNull(origin, "origin");
  }

  private static void requireEscalationName(String escalationName) {
    Texts.require(escalationName, "o nome da escalação");
  }

  private static void requireMessageName(String messageName) {
    Texts.require(messageName, "o nome da mensagem");
  }

  /** Toda etapa projetada tem o endereço no desenho e o nome na tela. */
  private static void requireStep(String step, String stepName) {
    Texts.require(step, "a etapa");
    Texts.require(stepName, "o nome da etapa");
  }
}
