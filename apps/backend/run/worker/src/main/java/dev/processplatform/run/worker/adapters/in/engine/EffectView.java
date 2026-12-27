package dev.processplatform.run.worker.adapters.in.engine;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

import dev.processplatform.process.graph.domain.model.RunKeyValue;
import dev.processplatform.run.core.domain.model.AwaitedKey;
import dev.processplatform.run.core.domain.model.SignalSubscription;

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
@JsonSubTypes({
    @JsonSubTypes.Type(value = EffectView.StepOpened.class,
        name = "step-opened"),
    @JsonSubTypes.Type(value = EffectView.CandidatesUnresolved.class,
        name = "candidates-unresolved"),
    @JsonSubTypes.Type(value = EffectView.TimerStarted.class,
        name = "timer-started"),
    @JsonSubTypes.Type(value = EffectView.SignalWaitStarted.class,
        name = "signal-wait-started"),
    @JsonSubTypes.Type(value = EffectView.DecisionTaken.class,
        name = "decision-taken"),
    @JsonSubTypes.Type(value = EffectView.MilestoneReached.class,
        name = "milestone-reached"),
    @JsonSubTypes.Type(value = EffectView.MilestoneSettled.class,
        name = "milestone-settled"),
    @JsonSubTypes.Type(value = EffectView.StepWithdrawn.class,
        name = "step-withdrawn"),
    @JsonSubTypes.Type(value = EffectView.IncidentOpened.class,
        name = "incident-opened"),
    @JsonSubTypes.Type(value = EffectView.IncidentResolved.class,
        name = "incident-resolved"),
    @JsonSubTypes.Type(value = EffectView.IncidentWithdrawn.class,
        name = "incident-withdrawn"),
    @JsonSubTypes.Type(value = EffectView.ChildStarted.class,
        name = "child-started"),
    @JsonSubTypes.Type(value = EffectView.ChildClosed.class,
        name = "child-closed"),
    @JsonSubTypes.Type(value = EffectView.ActivityStarted.class,
        name = "activity-started"),
    @JsonSubTypes.Type(value = EffectView.ActivityCompleted.class,
        name = "activity-completed"),
    @JsonSubTypes.Type(value = EffectView.CompensationStarted.class,
        name = "compensation-started"),
    @JsonSubTypes.Type(value = EffectView.CompensationCompleted.class,
        name = "compensation-completed"),
    @JsonSubTypes.Type(value = EffectView.ErrorThrown.class,
        name = "error-thrown"),
    @JsonSubTypes.Type(value = EffectView.ErrorCaught.class,
        name = "error-caught"),
    @JsonSubTypes.Type(value = EffectView.ErrorPropagated.class,
        name = "error-propagated"),
    @JsonSubTypes.Type(value = EffectView.EscalationThrown.class,
        name = "escalation-thrown"),
    @JsonSubTypes.Type(value = EffectView.EscalationCaught.class,
        name = "escalation-caught"),
    @JsonSubTypes.Type(value = EffectView.EscalationUnresolved.class,
        name = "escalation-unresolved"),
    @JsonSubTypes.Type(value = EffectView.EscalationPropagated.class,
        name = "escalation-propagated"),
    @JsonSubTypes.Type(value = EffectView.SignalSubscriptions.class,
        name = "signal-subscriptions"),
    @JsonSubTypes.Type(value = EffectView.SignalListeners.class,
        name = "signal-listeners"),
    @JsonSubTypes.Type(value = EffectView.SignalThrown.class,
        name = "signal-thrown"),
    @JsonSubTypes.Type(value = EffectView.SignalCaught.class,
        name = "signal-caught"),
    @JsonSubTypes.Type(value = EffectView.MessageWaitStarted.class,
        name = "message-wait-started"),
    @JsonSubTypes.Type(value = EffectView.MessageListeners.class,
        name = "message-listeners"),
    @JsonSubTypes.Type(value = EffectView.CorrelationKeys.class,
        name = "correlation-keys"),
    @JsonSubTypes.Type(value = EffectView.MessageSent.class,
        name = "message-sent"),
    @JsonSubTypes.Type(value = EffectView.MessageCaught.class,
        name = "message-caught"),
    @JsonSubTypes.Type(value = EffectView.ActivityCancelled.class,
        name = "activity-cancelled"),
    @JsonSubTypes.Type(value = EffectView.RepetitionStarted.class,
        name = "repetition-started"),
    @JsonSubTypes.Type(value = EffectView.RepetitionEnded.class,
        name = "repetition-ended"),
    @JsonSubTypes.Type(value = EffectView.RepetitionProblem.class,
        name = "repetition-problem"),
    @JsonSubTypes.Type(value = EffectView.BoundariesArmed.class,
        name = "boundaries-armed"),
    @JsonSubTypes.Type(value = EffectView.BoundaryTriggered.class,
        name = "boundary-triggered"),
    @JsonSubTypes.Type(value = EffectView.ScopeTerminated.class,
        name = "scope-terminated"),
    @JsonSubTypes.Type(value = EffectView.StartTaken.class,
        name = "start-taken"),
    @JsonSubTypes.Type(value = EffectView.InputsReceived.class,
        name = "inputs-received"),
    @JsonSubTypes.Type(value = EffectView.EventRaceDecided.class,
        name = "event-race-decided"),
    @JsonSubTypes.Type(value = EffectView.Finished.class, name = "finished")})
public sealed interface EffectView {

  /**
   * Uma etapa aberta para uma pessoa, com o formulário dela, o responsável já
   * resolvido e o instante em que ela vence ({@code AAAA-MM-DDTHH:MM:SSZ}).
   *
   * <p>
   * NOTE: {@code assignee} e {@code dueAt} faltam ({@code null}) na tarefa de
   * qualquer membro, na que não vence e na projeção pedida por um workflow
   * anterior a eles. {@code candidates} valem no lugar do responsável e
   * faltam na etapa que não os usa; a lista vazia é de ninguém, e por isso
   * vai no histórico assim mesmo.
   */
  record StepOpened(String activation, String step, String stepName,
      FormView form, AssigneeView assignee, String dueAt,
      @JsonInclude(JsonInclude.Include.NON_NULL) List<AssigneeView> candidates)
      implements
        EffectView {

    /** A etapa que não usa candidatos. */
    StepOpened(String activation, String step, String stepName, FormView form,
        AssigneeView assignee, String dueAt) {
      this(activation, step, stepName, form, assignee, dueAt, null);
    }

    public StepOpened {
      candidates = candidates == null ? null : List.copyOf(candidates);
    }
  }

  /**
   * O que faltou aos candidatos da tarefa que acabou de abrir, calculados ou
   * recortados pela unidade de uma pessoa.
   */
  record CandidatesUnresolved(String activation, String step,
      String stepName, List<CandidateGapView> gaps) implements EffectView {

    public CandidatesUnresolved {
      gaps = List.copyOf(gaps);
    }
  }

  /**
   * O que faltou a um candidato: a posição no desenho, a partir de um, o tipo
   * e o motivo.
   */
  record CandidateGapView(int position, String kind, String reason) {
  }

  /**
   * O temporizador passou a esperar o relógio, sem tarefa, até o instante em
   * que vence ({@code AAAA-MM-DDTHH:MM:SSZ}, ADR 0043).
   */
  record TimerStarted(String activation, String step, String stepName,
      String dueAt) implements EffectView {
  }

  /**
   * A espera por evento passou a esperar um sinal, sem tarefa (ADR 0043), com
   * o evento aguardado e o instante em que vence
   * ({@code AAAA-MM-DDTHH:MM:SSZ}); os dois faltam ({@code null}) quando o
   * desenho não traz o evento ou o prazo.
   */
  record SignalWaitStarted(String activation, String step, String stepName,
      String eventName, String dueAt) implements EffectView {
  }

  /**
   * A etapa foi resolvida: pela pessoa da ativação, pelo vencimento do
   * temporizador dela, pelo sinal ou pelo vencimento da espera por sinal, ou
   * pela regra. {@code firing} só existe na que saiu pelo temporizador dela.
   */
  record DecisionTaken(String activation, String step, String stepName,
      List<String> exits,
      @JsonInclude(JsonInclude.Include.NON_NULL) FiringView firing)
      implements
        EffectView {

    public DecisionTaken {
      exits = List.copyOf(exits);
    }

    /** A etapa que não saiu pelo temporizador. */
    DecisionTaken(String activation, String step, String stepName,
        List<String> exits) {
      this(activation, step, stepName, exits, null);
    }
  }

  /**
   * O disparo do temporizador de uma etapa: o instante previsto, o em que o
   * relógio armou e o em que ele disparou ({@code AAAA-MM-DDTHH:MM:SSZ}).
   */
  record FiringView(String dueAt, String armedAt, String firedAt) {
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
   * A etapa de uma pessoa, o temporizador, a espera por sinal ou a espera da
   * execução filha saiu sem a decisão dela:
   * interrompida ({@code interrupted}), com o caminho terminado
   * ({@code path_ended}), vencida pelo prazo da tarefa ({@code expired}),
   * dispensada pela condição de conclusão da etapa que se repete
   * ({@code completion_condition}) ou encerrada com o nível dela por um Fim de
   * término ({@code terminated}).
   */
  record StepWithdrawn(String activation, String step, String stepName,
      String reason) implements EffectView {
  }

  /**
   * A etapa parou num incidente, na mesma ativação (ADR 0043): a tarefa
   * vencida ({@code task-expired}), com o formulário dela, a espera por
   * vaga vencida ({@code capacity-expired}), com o marco, a execução filha
   * que falhou ou foi cancelada ({@code child-failed}), com um campo por
   * saída do subprocesso, a atividade do worker que falhou
   * ({@code activity-failed}) ou ficou com o efeito incerto
   * ({@code uncertain-effect}, ADR 0044), com um campo por propriedade da
   * saída e o motivo do worker, o erro sem captura ({@code unhandled-error}),
   * o ciclo que passou do máximo de voltas ({@code cycle-limit}, ADR 0041) ou
   * a repetição que não começou ({@code repetition-input}, ADR 0041), os três
   * sem formulário, ou a repetição de uma borda que não se calcula
   * ({@code timer-not-evaluated}) ou parou no limite do histórico
   * ({@code history-limit}), numa ativação própria e com o motivo; o que não se
   * aplica falta ({@code null}). {@code acceptsFailure} diz que o efeito
   * incerto pode ser registrado como falha.
   *
   * <p>
   * WHY: sem o motivo e sem a falha aceita, os campos saem do JSON, e a
   * projeção dos incidentes já gravados nos históricos fica igual.
   */
  record IncidentOpened(String activation, String incident, String step,
      String stepName, String cause, String milestone, FormView form,
      @JsonInclude(JsonInclude.Include.NON_NULL) DetailView detail,
      @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean acceptsFailure)
      implements
        EffectView {

    /** O incidente que não aceita ser registrado como falha. */
    IncidentOpened(String activation, String incident, String step,
        String stepName, String cause, String milestone, FormView form,
        DetailView detail) {
      this(activation, incident, step, stepName, cause, milestone, form,
          detail, false);
    }
  }

  /** O que o passo fez com os erros do processo. */
  sealed interface ErrorView extends EffectView {
  }

  /**
   * A etapa lançou o erro do processo ou o recebeu da filha, com a origem
   * ({@code event}, {@code activity} ou {@code child}).
   */
  record ErrorThrown(String step, String stepName,
      @JsonInclude(JsonInclude.Include.NON_NULL) String errorCode,
      String errorName, String origin) implements ErrorView {
  }

  /**
   * A exceção de erro da borda da etapa capturou o erro lançado;
   * {@code anyCode} diz se ela aceita qualquer código.
   */
  record ErrorCaught(String step, String stepName, String exception,
      String exceptionName,
      @JsonInclude(JsonInclude.Include.NON_NULL) String errorCode,
      @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean anyCode)
      implements
        ErrorView {
  }

  /** O erro sem captura na filha, que sobe para quem a chamou. */
  record ErrorPropagated(
      @JsonInclude(JsonInclude.Include.NON_NULL) String errorCode,
      String errorName) implements ErrorView {
  }

  /** O que o passo fez com as escalações do processo. */
  sealed interface EscalationView extends EffectView {
  }

  /**
   * A etapa lançou a escalação ou a recebeu da filha, com a origem
   * ({@code event} ou {@code child}).
   */
  record EscalationThrown(String step, String stepName,
      @JsonInclude(JsonInclude.Include.NON_NULL) String escalationCode,
      String escalationName, String origin) implements EscalationView {
  }

  /**
   * A exceção da borda da etapa capturou a escalação;
   * {@code interrupting} diz se a atividade saiu, e {@code anyCode}, se ela
   * aceita qualquer código.
   */
  record EscalationCaught(String step, String stepName, String exception,
      String exceptionName,
      @JsonInclude(JsonInclude.Include.NON_NULL) String escalationCode,
      boolean interrupting,
      @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean anyCode)
      implements
        EscalationView {
  }

  /** A escalação que ninguém capturou; o caminho que a lançou segue. */
  record EscalationUnresolved(String step, String stepName,
      @JsonInclude(JsonInclude.Include.NON_NULL) String escalationCode,
      String escalationName, String origin) implements EscalationView {
  }

  /** A escalação sem captura na filha, entregue a quem a chamou. */
  record EscalationPropagated(
      @JsonInclude(JsonInclude.Include.NON_NULL) String escalationCode,
      String escalationName) implements EscalationView {
  }

  /**
   * Os sinais que a execução escuta depois do passo, todos, como o
   * interpretador os informa; a projeção leva quem escuta cada um
   * ({@link SignalListeners}).
   */
  record SignalSubscriptions(List<SignalSubscription> subscriptions)
      implements
        EffectView {
  }

  /** Quem escuta sinais na execução depois do passo, todos. */
  record SignalListeners(List<SignalListenerView> listeners)
      implements
        EffectView {
  }

  /**
   * Uma escuta: sem {@code signal}, de qualquer sinal; sem {@code exception},
   * a espera da própria etapa.
   */
  record SignalListenerView(String step, String stepName, String activation,
      @JsonInclude(JsonInclude.Include.NON_NULL) String signal,
      @JsonInclude(JsonInclude.Include.NON_NULL) ExceptionView exception) {
  }

  /** A etapa lançou o sinal, com os valores da carga. */
  record SignalThrown(String step, String stepName, String signalName,
      Map<String, Object> values) implements EffectView {
  }

  /** A borda da etapa capturou o sinal. */
  record SignalCaught(String step, String stepName, String exception,
      String exceptionName, String signalName, boolean interrupting)
      implements
        EffectView {
  }

  /** O que o passo fez com as mensagens do processo. */
  sealed interface MessageView extends EffectView {
  }

  /**
   * A etapa passou a esperar uma das mensagens declaradas, sem tarefa, com o
   * instante em que vence ({@code AAAA-MM-DDTHH:MM:SSZ}), que falta na espera
   * sem prazo.
   */
  record MessageWaitStarted(String activation, String step, String stepName,
      List<String> messageNames,
      @JsonInclude(JsonInclude.Include.NON_NULL) String dueAt)
      implements
        MessageView {

    public MessageWaitStarted {
      messageNames = List.copyOf(messageNames);
    }
  }

  /** Quem espera mensagens na execução depois do passo, todos. */
  record MessageListeners(List<MessageListenerView> listeners)
      implements
        MessageView {
  }

  /**
   * Uma espera; sem {@code exception}, é a da própria etapa, e sem {@code keys},
   * a mensagem não leva chave de correlação nesse processo.
   */
  record MessageListenerView(String step, String stepName, String activation,
      String message,
      @JsonInclude(JsonInclude.Include.NON_NULL) ExceptionView exception,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<AwaitedKey> keys) {

    public MessageListenerView {
      keys = keys == null ? List.of() : List.copyOf(keys);
    }

    /** A espera que casa só pelo nome. */
    public MessageListenerView(String step, String stepName,
        String activation, String message, ExceptionView exception) {
      this(step, stepName, activation, message, exception, List.of());
    }
  }

  /** O valor de cada chave de correlação da execução depois do passo, todas. */
  record CorrelationKeys(List<RunKeyValue> keys) implements MessageView {

    public CorrelationKeys {
      keys = List.copyOf(keys);
    }
  }

  /**
   * A etapa enviou a mensagem, com os valores da carga e o prazo declarado em
   * que ela fica guardada sem ninguém a esperar, que falta ({@code null}) sem
   * um.
   */
  record MessageSent(String step, String stepName, String messageName,
      Map<String, Object> values,
      @JsonInclude(JsonInclude.Include.NON_NULL) String retention)
      implements
        MessageView {

    /** O envio da mensagem que não é guardada. */
    public MessageSent(String step, String stepName, String messageName,
        Map<String, Object> values) {
      this(step, stepName, messageName, values, null);
    }
  }

  /** A borda da etapa recebeu a mensagem. */
  record MessageCaught(String step, String stepName, String exception,
      String exceptionName, String messageName, boolean interrupting)
      implements
        MessageView {
  }

  /** O que o passo fez com os eventos de borda das atividades. */
  sealed interface BoundaryView extends EffectView {
  }

  /** As bordas que escutam por uma atividade ativa depois do passo, todas. */
  record BoundariesArmed(List<ArmedBoundaryView> boundaries)
      implements
        BoundaryView {

    public BoundariesArmed {
      boundaries = List.copyOf(boundaries);
    }
  }

  /**
   * Uma borda armada: a etapa e a ativação que ela atende, que falta no bloco
   * desenhado por dentro, o gatilho e o instante em que vence
   * ({@code AAAA-MM-DDTHH:MM:SSZ}), só na borda por tempo. {@code cycle} só
   * existe na que se repete.
   */
  record ArmedBoundaryView(String step,
      @JsonInclude(JsonInclude.Include.NON_NULL) String activation,
      String exception, String name, String trigger, boolean interrupting,
      @JsonInclude(JsonInclude.Include.NON_NULL) String dueAt,
      @JsonInclude(JsonInclude.Include.NON_NULL) BoundaryCycleView cycle) {

    /** A borda que não se repete. */
    ArmedBoundaryView(String step, String activation, String exception,
        String name, String trigger, boolean interrupting, String dueAt) {
      this(step, activation, exception, name, trigger, interrupting, dueAt,
          null);
    }
  }

  /**
   * O tempo da borda venceu: o instante previsto, o em que o relógio foi armado
   * e o em que ela disparou, e quantos itens do "para cada" ela cancelou.
   * {@code occurrence} é o número da ocorrência, só na borda que se repete.
   */
  record BoundaryTriggered(String step, String stepName, String exception,
      String exceptionName, String trigger, boolean interrupting, String dueAt,
      String armedAt, String firedAt, int cancelledItems,
      @JsonInclude(JsonInclude.Include.NON_NULL) Integer occurrence)
      implements
        BoundaryView {

    /** O disparo da borda que não se repete. */
    BoundaryTriggered(String step, String stepName, String exception,
        String exceptionName, String trigger, boolean interrupting,
        String dueAt, String armedAt, String firedAt, int cancelledItems) {
      this(step, stepName, exception, exceptionName, trigger, interrupting,
          dueAt, armedAt, firedAt, cancelledItems, null);
    }
  }

  /**
   * A atividade que o worker Go executava na ativação foi cancelada, e o efeito
   * dela pode ter ocorrido: pela borda que interrompeu a etapa ou pelo Fim de
   * término ({@code termination}). A mensagem só existe na borda que recebeu
   * uma, e a borda falta também no histórico gravado antes de ela entrar na
   * projeção.
   */
  record ActivityCancelled(String activation, String step, String stepName,
      String activityTitle,
      @JsonInclude(JsonInclude.Include.NON_NULL) String messageName,
      @JsonInclude(JsonInclude.Include.NON_NULL) String exception,
      @JsonInclude(JsonInclude.Include.NON_NULL) String exceptionName,
      @JsonInclude(JsonInclude.Include.NON_NULL) String trigger,
      @JsonInclude(JsonInclude.Include.NON_NULL) TerminationView termination)
      implements
        BoundaryView {

    /** A atividade que uma borda cancelou. */
    ActivityCancelled(String activation, String step, String stepName,
        String activityTitle, String messageName, String exception,
        String exceptionName, String trigger) {
      this(activation, step, stepName, activityTitle, messageName, exception,
          exceptionName, trigger, null);
    }

    /** A atividade que um Fim de término cancelou. */
    ActivityCancelled(String activation, String step, String stepName,
        String activityTitle, TerminationView termination) {
      this(activation, step, stepName, activityTitle, null, null, null, null,
          termination);
    }
  }

  /** O que o passo fez com a repetição de uma etapa. */
  sealed interface RepetitionView extends EffectView {
  }

  /**
   * A etapa começou a se repetir, no modo ({@code sequential} ou
   * {@code parallel}), com quantas instâncias a origem deu.
   */
  record RepetitionStarted(String step, String stepName, String mode,
      int instancesToGenerate) implements RepetitionView {
  }

  /**
   * A repetição acabou: quantas instâncias abriram, concluíram e terminaram
   * sem concluir, e por quê ({@code all_instances},
   * {@code completion_condition}, {@code interrupted} ou
   * {@code path_ended}).
   */
  record RepetitionEnded(String step, String stepName, String mode,
      int created, int completed, int terminated, String ending)
      implements
        RepetitionView {
  }

  /** A condição de conclusão não se calculou, e a repetição seguiu. */
  record RepetitionProblem(String step, String stepName, String expression,
      String message) implements RepetitionView {
  }

  /**
   * O motivo da falha da atividade, como o worker o deu; {@code code} falta
   * no efeito incerto informado sem código.
   */
  record DetailView(
      @JsonInclude(JsonInclude.Include.NON_NULL) String code,
      String message) {
  }

  /** O workflow aplicou a resolução do incidente, com o tipo dela. */
  record IncidentResolved(String activation, String incident, String kind)
      implements
        EffectView {
  }

  /**
   * A etapa do incidente saiu por outro caminho: interrompida
   * ({@code interrupted}), com o caminho terminado ({@code path_ended}) ou
   * encerrada com o nível dela ({@code terminated}).
   */
  record IncidentWithdrawn(String activation, String incident, String reason)
      implements
        EffectView {
  }

  /**
   * A etapa de subprocesso iniciou a execução filha da versão chamada
   * (ADR 0043), que a mesma ativação passa a esperar.
   */
  record ChildStarted(String activation, String step, String stepName,
      String childRunId, String processId, int processVersion)
      implements
        EffectView {
  }

  /**
   * A execução filha que a ativação esperava fechou: concluída
   * ({@code completed}), cancelada ({@code cancelled}) ou com falha
   * ({@code failed}).
   */
  record ChildClosed(String activation, String childRunId, String cause)
      implements
        EffectView {
  }

  /**
   * A etapa passou a esperar a atividade do catálogo que o worker Go executa
   * (ADR 0044): o nome versionado, o título, o nome da conexão e a chave do
   * efeito da tentativa.
   */
  record ActivityStarted(String activation, String step, String stepName,
      String activityType, String activityTitle, String connectionName,
      String effectKey)
      implements
        EffectView {
  }

  /** O worker concluiu a atividade, com o resumo do efeito. */
  record ActivityCompleted(String activation, String summary)
      implements
        EffectView {
  }

  /**
   * A execução cancelada abriu a tarefa que desfaz uma etapa concluída
   * (ADR 0043): o endereço e o nome da etapa, o formulário da tarefa e quem
   * desfaz, já resolvido ({@code null} é a tarefa de qualquer membro).
   */
  record CompensationStarted(String activation, String compensationOf,
      String stepName, FormView form, AssigneeView assignee)
      implements
        EffectView {
  }

  /** Uma pessoa concluiu a tarefa que desfazia a etapa (ADR 0043). */
  record CompensationCompleted(String activation, String compensationOf)
      implements
        EffectView {
  }

  /**
   * Como a execução começou e que caminho um evento abriu: o Início usado, as
   * entradas da chamada e a corrida decidida.
   */
  sealed interface RouteView extends EffectView {
  }

  /**
   * O Início por onde a execução começou, quando alguém o escolheu ou um evento
   * a iniciou: {@code trigger} falta no Início simples, e {@code eventName}, o
   * nome do sinal ou da mensagem, também no tempo.
   */
  record StartTaken(String step, String stepName,
      @JsonInclude(JsonInclude.Include.NON_NULL) String trigger,
      @JsonInclude(JsonInclude.Include.NON_NULL) String eventName)
      implements
        RouteView {
  }

  /** A filha começou com as entradas da chamada, só pelo nome delas. */
  record InputsReceived(List<String> names) implements RouteView {
  }

  /** Um caminho do gateway: o endereço e o nome da etapa que espera. */
  record BranchView(String step, String name) {
  }

  /**
   * O gateway baseado em eventos {@code step} seguiu por {@code winner}, cujo
   * evento, do tipo {@code trigger}, foi o primeiro; as demais esperas
   * fecharam.
   */
  record EventRaceDecided(String step, String stepName, BranchView winner,
      @JsonInclude(JsonInclude.Include.NON_NULL) String trigger,
      List<BranchView> lost) implements RouteView {
  }

  /** O que o passo encerrou: um nível, por um Fim de término, ou a execução. */
  sealed interface EndView extends EffectView {
  }

  /** O Fim de término: o endereço e o nome dele no desenho. */
  record TerminationView(String step, String name) {
  }

  /**
   * O Fim de término {@code step} encerrou o nível dele: o subprocesso
   * {@code scope}, que falta quando o nível é a execução inteira, com quantas
   * etapas, itens de "para cada", atividades em curso e caminhos do mesmo passo
   * ficaram sem terminar.
   */
  record ScopeTerminated(String step, String stepName,
      @JsonInclude(JsonInclude.Include.NON_NULL) String scope,
      @JsonInclude(JsonInclude.Include.NON_NULL) String scopeName,
      int cancelledSteps, int cancelledItems, int cancelledActivities,
      int droppedArrivals) implements EndView {
  }

  /**
   * A execução chegou ao fim, com o desfecho do Fim e, quando um Fim de término
   * a encerrou, qual foi.
   */
  record Finished(String outcomeKind, String outcomeLabel,
      @JsonInclude(JsonInclude.Include.NON_NULL) TerminationView termination)
      implements
        EndView {

    /** O fim em que cada caminho acabou sozinho. */
    Finished(String outcomeKind, String outcomeLabel) {
      this(outcomeKind, outcomeLabel, null);
    }
  }

  /**
   * O que a pessoa pode fazer na etapa: o tipo do nó, como ela se resolve
   * ({@code complete} ou {@code choose}), as saídas, as exceções, os campos e
   * os valores com que os campos começam, pelo id.
   *
   * <p>
   * NOTE: {@code initialValues} falta ({@code null}) na projeção pedida por um
   * workflow anterior a eles, e vira vazio. {@code item} só existe na tarefa
   * de um item de um "para cada", e {@code description}, na tarefa de
   * compensação; os dois saem do JSON nas demais, para a projeção delas ficar
   * igual à dos históricos gravados. {@code brief}, o que a pessoa lê para
   * fazer a tarefa, também só existe na tarefa humana e na aprovação das
   * versões da semântica 4 em diante, e {@code repetition}, na que se repete.
   */
  record FormView(String kind, String resolution, List<OptionView> choices,
      List<ExceptionView> exceptions, List<FieldView> fields,
      Map<String, Object> initialValues,
      @JsonInclude(JsonInclude.Include.NON_NULL) ItemView item,
      @JsonInclude(JsonInclude.Include.NON_NULL) String description,
      @JsonInclude(JsonInclude.Include.NON_NULL) TaskBriefView brief,
      @JsonInclude(JsonInclude.Include.NON_NULL) InstanceView repetition) {

    public FormView {
      choices = List.copyOf(choices);
      exceptions = List.copyOf(exceptions);
      fields = List.copyOf(fields);
      initialValues = initialValues == null
          ? Map.of()
          : Collections.unmodifiableMap(new LinkedHashMap<>(initialValues));
    }

    /** O formulário da etapa que acontece uma vez. */
    FormView(String kind, String resolution, List<OptionView> choices,
        List<ExceptionView> exceptions, List<FieldView> fields,
        Map<String, Object> initialValues, ItemView item, String description,
        TaskBriefView brief) {
      this(kind, resolution, choices, exceptions, fields, initialValues, item,
          description, brief, null);
    }

    /** O formulário sem nada a ler além dele. */
    FormView(String kind, String resolution, List<OptionView> choices,
        List<ExceptionView> exceptions, List<FieldView> fields,
        Map<String, Object> initialValues, ItemView item,
        String description) {
      this(kind, resolution, choices, exceptions, fields, initialValues, item,
          description, null);
    }

    FormView withBrief(TaskBriefView read) {
      return new FormView(kind, resolution, choices, exceptions, fields,
          initialValues, item, description, read, repetition);
    }
  }

  record OptionView(String id, String name) {
  }

  /** O item de um "para cada": a posição e o valor, texto ou número. */
  record ItemView(int index, Object value) {
  }

  /**
   * A instância da etapa que se repete: a posição, a partir de 1, entre as que
   * a origem deu e o item da lista, que falta nas outras origens.
   */
  record InstanceView(String mode, int loopCounter, int instancesToGenerate,
      @JsonInclude(JsonInclude.Include.NON_NULL) Object item) {
  }

  /**
   * Uma pessoa ({@code person}) ou um papel ({@code role}), pelo id; entre os
   * candidatos, também um grupo ({@code group}), um cargo ({@code position})
   * ou uma unidade ({@code unit}).
   */
  record AssigneeView(String kind, String id) {
  }

  /** Uma exceção presa à etapa, com a marca de interruptiva. */
  record ExceptionView(String id, String name, boolean interrupting) {
  }

  /**
   * Um campo da etapa; {@code itemType} só existe no campo de lista,
   * {@code visibleWhen}, a regra que o mostra (ADR 0019), só no campo que tem
   * uma, e {@code key}, o nome que as regras citam, só no formulário em que
   * algum campo tem regra. {@code file}, os tipos e o tamanho aceitos, só
   * existe no campo de arquivo (ADR 0053), e {@code check}, a conferência por
   * API, só no campo de texto que a tem (ADR 0054).
   *
   * <p>
   * WHY: o que falta sai do JSON, e a projeção das etapas sem lista e sem
   * regra fica igual à dos históricos já gravados.
   */
  record FieldView(String id, String label, String type, boolean required,
      List<String> options,
      @JsonInclude(JsonInclude.Include.NON_NULL) String itemType,
      @JsonInclude(JsonInclude.Include.NON_NULL) String key,
      @JsonInclude(JsonInclude.Include.NON_NULL) String visibleWhen,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<FieldView> fields,
      @JsonInclude(JsonInclude.Include.NON_NULL) FileView file,
      @JsonInclude(JsonInclude.Include.NON_NULL) CheckView check) {

    public FieldView {
      options = List.copyOf(options);
      fields = fields == null ? List.of() : List.copyOf(fields);
    }

    /** O campo sem conferência por API. */
    FieldView(String id, String label, String type, boolean required,
        List<String> options, String itemType, String key, String visibleWhen,
        List<FieldView> fields, FileView file) {
      this(id, label, type, required, options, itemType, key, visibleWhen,
          fields, file, null);
    }
  }

  record FileView(List<String> types, int maxBytes) {
  }

  record CheckView(String connectionId, String path, String message,
      String whenUnavailable) {
  }
}
