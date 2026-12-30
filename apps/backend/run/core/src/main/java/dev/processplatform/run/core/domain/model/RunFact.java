package dev.processplatform.run.core.domain.model;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Fato da execução, no passado, com dados simples.
 *
 * <p>
 * NOTE: {@code type()} segue {@code <agregado>.<fato>.v<n>}, o tipo do envelope
 * da outbox (ADR 0032). Saem do serviço os fatos com esquema em
 * {@code packages/contracts} ({@code task.dispatched.v1},
 * {@code card.milestone-requested.v1}, {@code run.paused.v1},
 * {@code run.resumed.v1}, {@code run.closed.v1},
 * {@code run.decision-rejected.v1}, {@code task.withdrawn.v1},
 * {@code run.signal-thrown.v1}, {@code run.message-sent.v1},
 * {@code run.message-requested.v1}, {@code run.boundary-triggered.v1},
 * {@code run.ad-hoc-activity-requested.v1} e
 * {@code run.ad-hoc-activity-cancel-requested.v1}) e os cinco comandos internos que vão ao
 * worker pela fila de entrada ({@code run.cancel-requested.v1},
 * {@code run.pause-requested.v1}, {@code run.resume-requested.v1}, ADR
 * 0040, e {@code run.signal-requested.v1} e
 * {@code run.incident-resolution-requested.v1}, ADR 0043); os demais ficam na
 * execução. O {@code aggregateId} de todos é o {@code runId}.
 */
public sealed interface RunFact {

  Occurrence occurrence();

  String type();

  /** O fato que muda um incidente, que tem item próprio na projeção. */
  sealed interface AboutIncident extends RunFact {

    String incidentId();
  }

  /** O fato da execução filha de uma etapa, do começo à saída dela. */
  sealed interface AboutChild extends RunFact {
  }

  /**
   * O fato da atividade que o worker executa por uma etapa. O cancelamento dela
   * pela borda é um fato da borda ({@link AboutBoundary}).
   */
  sealed interface AboutActivity extends RunFact {
  }

  /** O fato da migração da execução para outra versão (ADR 0049). */
  sealed interface AboutMigration extends RunFact {
  }

  /**
   * O fato de um evento do processo: um erro, uma escalação, um sinal, uma
   * mensagem ou o término de um nível.
   */
  sealed interface AboutProcessEvent extends RunFact {
  }

  /** O fato de uma mensagem do processo, do envio ao recebimento. */
  sealed interface AboutMessage extends AboutProcessEvent {
  }

  /** O fato de um evento de borda: o disparo e a atividade que ele cancelou. */
  sealed interface AboutBoundary extends AboutProcessEvent {
  }

  /**
   * O fato de como a execução começou ou do caminho que um evento abriu: o
   * Início usado, as entradas da chamada e a corrida.
   */
  sealed interface AboutRoute extends AboutProcessEvent {
  }

  /**
   * A execução começou no Início escolhido no vínculo ou no do evento que
   * ocorreu. NOTE: sem este fato, ela começou no único Início simples, que
   * ninguém escolheu.
   */
  record RunStartTaken(Occurrence occurrence, StartTaken start)
      implements
        AboutRoute {

    @Override
    public String type() {
      return "run.start-taken.v1";
    }
  }

  /**
   * A execução filha começou com as entradas da chamada. NOTE: leva só os
   * nomes; os valores ficam nos dados da etapa que chama, na execução mãe.
   */
  record InputsReceived(Occurrence occurrence, List<String> names)
      implements
        AboutRoute {

    public InputsReceived {
      names = List.copyOf(names);
    }

    @Override
    public String type() {
      return "run.inputs-received.v1";
    }
  }

  /** O primeiro evento de um gateway decidiu o caminho e fechou os outros. */
  record EventRaceDecided(Occurrence occurrence, EventRace race)
      implements
        AboutRoute {

    @Override
    public String type() {
      return "run.event-race-decided.v1";
    }
  }

  /**
   * A etapa parou e espera uma pessoa resolver (ADR 0043): a tarefa vencida
   * com a política de abrir incidente ({@code task-expired}), a espera por
   * vaga vencida ({@code capacity-expired}, com o marco), a execução filha
   * que falhou ({@code child-failed}), a atividade que falhou
   * ({@code activity-failed}) ou ficou com o efeito incerto
   * ({@code uncertain-effect}, ADR 0044), com o motivo do worker, o erro que
   * ninguém capturou ({@code unhandled-error}), com o erro lançado, o ciclo
   * que passou do máximo de voltas ({@code cycle-limit}, ADR 0041) ou a origem
   * da repetição que não se calculou ({@code repetition-input}). Na borda que
   * se repete, a repetição que não se calcula ({@code timer-not-evaluated}) ou
   * a que parou no limite do histórico do motor ({@code history-limit}), com o
   * motivo.
   */
  record IncidentOpened(Occurrence occurrence, String incidentId,
      String activationId, String step, String stepName, String cause,
      Optional<String> milestone, Optional<Incident.Detail> detail)
      implements
        AboutIncident {

    /** O incidente que não vem da atividade, sem o motivo da falha. */
    public IncidentOpened(Occurrence occurrence, String incidentId,
        String activationId, String step, String stepName, String cause,
        Optional<String> milestone) {
      this(occurrence, incidentId, activationId, step, stepName, cause,
          milestone, Optional.empty());
    }

    @Override
    public String type() {
      return "run.incident-opened.v1";
    }
  }

  /**
   * A pessoa pediu a resolução de um incidente; é também o comando interno
   * que a leva ao worker.
   */
  record IncidentResolutionRequested(Occurrence occurrence, String incidentId,
      String activationId, String kind, Optional<String> exit,
      Map<String, Object> values, Optional<TaskAssignee> assignee,
      Optional<String> note, List<String> notChecked,
      Optional<CheckOverride> override) implements AboutIncident {

    public IncidentResolutionRequested {
      values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
      notChecked = List.copyOf(notChecked);
    }

    /** O pedido sem nada da conferência. */
    public IncidentResolutionRequested(Occurrence occurrence, String incidentId,
        String activationId, String kind, Optional<String> exit,
        Map<String, Object> values, Optional<TaskAssignee> assignee,
        Optional<String> note) {
      this(occurrence, incidentId, activationId, kind, exit, values, assignee,
          note, List.of(), Optional.empty());
    }

    @Override
    public String type() {
      return "run.incident-resolution-requested.v1";
    }
  }

  /**
   * O motor recusou a resolução, e o incidente volta a ficar aberto: a
   * execução encerrada ({@code run_closed}) ou pausada ({@code run_paused}),
   * o incidente que já não estava aberto nele ({@code incident_resolved}) ou
   * a saída e os valores que a etapa não aceita ({@code invalid_resolution},
   * com a frase do interpretador).
   */
  record IncidentResolutionRejected(Occurrence occurrence, String incidentId,
      String reason, Optional<String> message) implements AboutIncident {

    @Override
    public String type() {
      return "run.incident-resolution-rejected.v1";
    }
  }

  /** O motor aplicou a resolução do incidente, com o tipo dela. */
  record IncidentResolved(Occurrence occurrence, String incidentId,
      String activationId, String kind) implements AboutIncident {

    @Override
    public String type() {
      return "run.incident-resolved.v1";
    }
  }

  /**
   * A etapa do incidente aberto saiu por outro caminho: interrompida
   * ({@code interrupted}), com o caminho terminado ({@code path_ended}) ou
   * encerrada por um Fim de término ({@code terminated}).
   */
  record IncidentWithdrawn(Occurrence occurrence, String incidentId,
      String activationId, String reason) implements AboutIncident {

    @Override
    public String type() {
      return "run.incident-withdrawn.v1";
    }
  }

  /**
   * A etapa lançou o erro do processo ou o recebeu da filha, com a origem
   * ({@code event}, {@code activity} ou {@code child}).
   */
  record ErrorThrown(Occurrence occurrence, String step, String stepName,
      Optional<String> errorCode, String errorName, String origin)
      implements
        AboutProcessEvent {

    @Override
    public String type() {
      return "run.error-thrown.v1";
    }
  }

  /**
   * A exceção de erro da borda da etapa capturou o erro lançado;
   * {@code anyCode} diz se ela aceita qualquer código.
   */
  record ErrorCaught(Occurrence occurrence, String step, String stepName,
      String exception, String exceptionName, Optional<String> errorCode,
      boolean anyCode) implements AboutProcessEvent {

    @Override
    public String type() {
      return "run.error-caught.v1";
    }
  }

  /** O erro sem captura na filha, que a termina e sobe para quem a chamou. */
  record ErrorPropagated(Occurrence occurrence, Optional<String> errorCode,
      String errorName) implements AboutProcessEvent {

    @Override
    public String type() {
      return "run.error-propagated.v1";
    }
  }

  /**
   * A etapa lançou a escalação ou a recebeu da filha, com a origem
   * ({@code event} ou {@code child}).
   */
  record EscalationThrown(Occurrence occurrence, String step, String stepName,
      Optional<String> escalationCode, String escalationName, String origin)
      implements
        AboutProcessEvent {

    @Override
    public String type() {
      return "run.escalation-thrown.v1";
    }
  }

  /**
   * A exceção da borda da etapa capturou a escalação;
   * {@code interrupting} diz se a atividade saiu, e {@code anyCode}, se ela
   * aceita qualquer código.
   */
  record EscalationCaught(Occurrence occurrence, String step, String stepName,
      String exception, String exceptionName, Optional<String> escalationCode,
      boolean interrupting, boolean anyCode) implements AboutProcessEvent {

    @Override
    public String type() {
      return "run.escalation-caught.v1";
    }
  }

  /** A escalação que ninguém capturou; o caminho que a lançou segue. */
  record EscalationUnresolved(Occurrence occurrence, String step,
      String stepName, Optional<String> escalationCode, String escalationName,
      String origin) implements AboutProcessEvent {

    @Override
    public String type() {
      return "run.escalation-unresolved.v1";
    }
  }

  /** A escalação sem captura na filha, entregue a quem a chamou. */
  record EscalationPropagated(Occurrence occurrence,
      Optional<String> escalationCode, String escalationName)
      implements
        AboutProcessEvent {

    @Override
    public String type() {
      return "run.escalation-propagated.v1";
    }
  }

  /**
   * A etapa lançou o sinal. Vai ao barramento, para o worker difundi-lo às
   * outras execuções que o escutam, com os valores da carga.
   */
  record SignalThrown(Occurrence occurrence, String step, String stepName,
      String signalName, Map<String, Object> values)
      implements
        AboutProcessEvent {

    public SignalThrown {
      values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    @Override
    public String type() {
      return "run.signal-thrown.v1";
    }
  }

  /**
   * A borda da etapa capturou o sinal; {@code interrupting} diz se a
   * atividade saiu.
   */
  record SignalCaught(Occurrence occurrence, String step, String stepName,
      String exception, String exceptionName, String signalName,
      boolean interrupting) implements AboutProcessEvent {

    @Override
    public String type() {
      return "run.signal-caught.v1";
    }
  }

  /**
   * A etapa enviou a mensagem. Vai ao barramento, para o worker entregá-la à
   * espera de outra execução e o serviço de integrações levá-la aos webhooks,
   * com os valores da carga. {@code retention} é o prazo declarado (ISO 8601)
   * em que ela fica guardada sem ninguém a esperar.
   */
  record MessageSent(Occurrence occurrence, String step, String stepName,
      String messageName, Map<String, Object> values,
      Optional<String> retention)
      implements
        AboutMessage {

    public MessageSent {
      values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
      Objects.requireNonNull(retention, "retention");
    }

    /** O envio da mensagem que não é guardada. */
    public MessageSent(Occurrence occurrence, String step, String stepName,
        String messageName, Map<String, Object> values) {
      this(occurrence, step, stepName, messageName, values, Optional.empty());
    }

    @Override
    public String type() {
      return "run.message-sent.v1";
    }
  }

  /**
   * A borda da etapa recebeu a mensagem; {@code interrupting} diz se a
   * atividade saiu.
   */
  record MessageCaught(Occurrence occurrence, String step, String stepName,
      String exception, String exceptionName, String messageName,
      boolean interrupting) implements AboutMessage {

    @Override
    public String type() {
      return "run.message-caught.v1";
    }
  }

  /**
   * A etapa passou a esperar a mensagem, sem tarefa: com o nome de cada uma
   * que serve e o instante em que vence, quando tem prazo.
   */
  record MessageWaitStarted(Occurrence occurrence, String activationId,
      String step, String stepName, List<String> messageNames,
      Optional<Instant> dueAt) implements AboutMessage {

    public MessageWaitStarted {
      messageNames = List.copyOf(messageNames);
    }

    @Override
    public String type() {
      return "run.message-wait-started.v1";
    }
  }

  /**
   * A espera de mensagem saiu sem a mensagem nem o vencimento: interrompida
   * ({@code interrupted}), com o caminho terminado ({@code path_ended}) ou
   * encerrada por um Fim de término ({@code terminated}).
   */
  record MessageWaitWithdrawn(Occurrence occurrence, String activationId,
      String reason) implements AboutMessage {

    @Override
    public String type() {
      return "run.message-wait-withdrawn.v1";
    }
  }

  /**
   * A pessoa registrou uma mensagem para a espera de uma ativação
   * ({@code messageId} é a {@code Idempotency-Key} do pedido); é também o
   * comando que a leva ao worker, com os valores da carga.
   */
  record MessageRequested(Occurrence occurrence, String activationId,
      String messageName, String messageId, Map<String, Object> values)
      implements
        AboutMessage {

    public MessageRequested {
      values = Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    @Override
    public String type() {
      return "run.message-requested.v1";
    }
  }

  /**
   * O motor recusou a mensagem: a execução já tinha sido encerrada
   * ({@code run_closed}) ou a ativação já não a esperava
   * ({@code activation_not_waiting}).
   */
  record MessageRejected(Occurrence occurrence, String activationId,
      String messageName, String messageId, String reason)
      implements
        AboutMessage {

    @Override
    public String type() {
      return "run.message-rejected.v1";
    }
  }

  /**
   * A borda que interrompe, por qualquer gatilho, ou o Fim de término cancelou
   * a atividade em curso: o efeito dela fora da plataforma pode ter ocorrido. A
   * mensagem só existe na borda que recebeu uma, e o Fim de término só quando
   * foi ele que a cancelou.
   */
  record ActivityCancelled(Occurrence occurrence, String activationId,
      String step, String stepName, String activityTitle,
      Optional<String> messageName, Optional<BoundaryRef> boundary,
      Optional<Termination> termination) implements AboutBoundary {

    /** A atividade que uma borda cancelou. */
    public ActivityCancelled(Occurrence occurrence, String activationId,
        String step, String stepName, String activityTitle,
        Optional<String> messageName, Optional<BoundaryRef> boundary) {
      this(occurrence, activationId, step, stepName, activityTitle, messageName,
          boundary, Optional.empty());
    }

    @Override
    public String type() {
      return "run.activity-cancelled.v1";
    }
  }

  /**
   * A borda disparou sem ninguém a acionar: hoje, só a de tempo, com o instante
   * previsto e o do disparo; {@code cancelledItems} é quantos itens do "para
   * cada" ela deixou sem terminar.
   */
  record BoundaryTriggered(Occurrence occurrence, String step, String stepName,
      BoundaryRef boundary, boolean interrupting, BoundaryFiring firing,
      int cancelledItems) implements AboutBoundary {

    @Override
    public String type() {
      return "run.boundary-triggered.v1";
    }
  }

  /**
   * A etapa de subprocesso iniciou a execução filha da versão chamada
   * (ADR 0043).
   */
  record ChildStarted(Occurrence occurrence, String activationId, String step,
      String stepName, String childRunId, String processId,
      int processVersion) implements AboutChild {

    @Override
    public String type() {
      return "run.child-started.v1";
    }
  }

  /**
   * A execução filha que a etapa esperava fechou: concluída
   * ({@code completed}), cancelada ({@code cancelled}) ou com falha
   * ({@code failed}).
   */
  record ChildClosed(Occurrence occurrence, String activationId,
      String childRunId, String cause) implements AboutChild {

    @Override
    public String type() {
      return "run.child-closed.v1";
    }
  }

  /**
   * A etapa que esperava a execução filha saiu por outro caminho, sem o fim
   * dela, com o motivo ({@link InterpreterEffect.StepWithdrawn.Reason}); a filha
   * é cancelada ou segue, pela política do subprocesso.
   */
  record ChildWithdrawn(Occurrence occurrence, String activationId,
      String childRunId, String reason) implements AboutChild {

    @Override
    public String type() {
      return "run.child-withdrawn.v1";
    }
  }

  /**
   * A etapa passou a esperar a atividade do catálogo que o worker executa
   * (ADR 0044): o nome versionado, o título, o nome da conexão e a chave
   * do efeito da tentativa; fica na linha do tempo da execução.
   */
  record ActivityStarted(Occurrence occurrence, String activationId,
      String step, String stepName, String activityType,
      String activityTitle, String connectionName, String effectKey)
      implements
        AboutActivity {

    @Override
    public String type() {
      return "run.activity-started.v1";
    }
  }

  /**
   * O worker concluiu a atividade da etapa, com o resumo do efeito
   * ({@code HTTP 201}); fica na linha do tempo da execução.
   */
  record ActivityCompleted(Occurrence occurrence, String activationId,
      String step, String stepName, String activityTitle, String summary)
      implements
        AboutActivity {

    @Override
    public String type() {
      return "run.activity-completed.v1";
    }
  }

  /**
   * A etapa que esperava a atividade saiu por outro caminho, com o motivo
   * ({@link InterpreterEffect.StepWithdrawn.Reason}); o fim dela não muda a
   * execução. Só a borda que interrompe e o término cancelam a atividade
   * ({@link ActivityCancelled}). Fica na linha do tempo da execução.
   */
  record ActivityWithdrawn(Occurrence occurrence, String activationId,
      String reason) implements AboutActivity {

    @Override
    public String type() {
      return "run.activity-withdrawn.v1";
    }
  }

  /**
   * A execução cancelada abriu a tarefa que desfaz a etapa concluída
   * ({@code compensationOf}, o endereço dela, com o nome dela), ADR 0043.
   */
  record CompensationStarted(Occurrence occurrence, String activationId,
      String compensationOf, String stepName) implements RunFact {

    @Override
    public String type() {
      return "run.compensation-started.v1";
    }
  }

  /** A tarefa que desfazia a etapa concluída foi concluída (ADR 0043). */
  record CompensationCompleted(Occurrence occurrence, String activationId,
      String compensationOf) implements RunFact {

    @Override
    public String type() {
      return "run.compensation-completed.v1";
    }
  }

  record RunStarted(Occurrence occurrence, String cardId, String boardId,
      String processId, int processVersion, String bindingKey,
      int bindingVersion, String trigger, Optional<String> migratedFrom)
      implements
        RunFact {

    public RunStarted(Occurrence occurrence, String cardId, String boardId,
        String processId, int processVersion, String bindingKey,
        int bindingVersion, String trigger) {
      this(occurrence, cardId, boardId, processId, processVersion, bindingKey,
          bindingVersion, trigger, Optional.empty());
    }

    @Override
    public String type() {
      return "run.started.v1";
    }
  }

  /** O pedido de migração ficou pendente na execução pausada. */
  record MigrationRequested(Occurrence occurrence)
      implements
        AboutMigration {

    @Override
    public String type() {
      return "run.migration-requested.v1";
    }
  }

  /** O pedido de migração pendente foi desfeito antes do ponto sem volta. */
  record MigrationAborted(Occurrence occurrence)
      implements
        AboutMigration {

    @Override
    public String type() {
      return "run.migration-aborted.v1";
    }
  }

  /**
   * O pedido de troca da reserva do cartão para a execução nova, que o
   * {@code board} responde com {@code card.run-swapped.v1}.
   */
  record MigrationSwapRequested(Occurrence occurrence, String migrationId,
      String cardId, String boardId, String fromRunId, String toRunId,
      String processId, int toVersion, List<String> milestoneKeys)
      implements
        AboutMigration {

    public MigrationSwapRequested {
      milestoneKeys = List.copyOf(milestoneKeys);
    }

    @Override
    public String type() {
      return "card.run-swap-requested.v1";
    }
  }

  /**
   * A execução foi fechada pela migração e a execução nova tomou o lugar dela
   * no cartão; é o fato de {@code run.migrated.v1}, sem {@code run.closed.v1}.
   */
  record RunMigrated(Occurrence occurrence, String migratedTo, String processId,
      int fromVersion, int toVersion, String cardId, String boardId,
      String activationId, String requestedBy, String migrationId)
      implements
        AboutMigration {

    @Override
    public String type() {
      return "run.migrated.v1";
    }
  }

  /**
   * NOTE: {@code assignee} e {@code dueAt} faltam na tarefa de qualquer
   * membro e na que não vence; a mensagem os leva só quando existem.
   * {@code candidates} faltam na tarefa que não os usa, e vazios vão na
   * mensagem assim mesmo: a lista vazia é de ninguém, e a falta dela não.
   */
  record TaskDispatched(Occurrence occurrence, String taskId,
      String activationId, String cardId, String boardId, String processId,
      int processVersion, String step, String stepName, TaskForm form,
      Optional<TaskAssignee> assignee, Optional<Instant> dueAt,
      Optional<TaskCandidates> candidates) implements RunFact {

    /** A tarefa que não usa candidatos. */
    public TaskDispatched(Occurrence occurrence, String taskId,
        String activationId, String cardId, String boardId, String processId,
        int processVersion, String step, String stepName, TaskForm form,
        Optional<TaskAssignee> assignee, Optional<Instant> dueAt) {
      this(occurrence, taskId, activationId, cardId, boardId, processId,
          processVersion, step, stepName, form, assignee, dueAt,
          Optional.empty());
    }

    @Override
    public String type() {
      return "task.dispatched.v1";
    }
  }

  /**
   * O que faltou aos candidatos da tarefa que abriu, calculados por expressão
   * ou recortados pela unidade de uma pessoa; fica na linha do tempo da
   * execução.
   */
  record CandidatesUnresolved(Occurrence occurrence, String activationId,
      String step, String stepName, List<CandidateGap> gaps)
      implements
        RunFact {

    public CandidatesUnresolved {
      gaps = List.copyOf(gaps);
    }

    @Override
    public String type() {
      return "run.candidates-unresolved.v1";
    }
  }

  /**
   * O temporizador passou a esperar o relógio até {@code dueAt}, sem tarefa
   * (ADR 0043); fica na linha do tempo da execução.
   */
  record TimerStarted(Occurrence occurrence, String activationId,
      String step, String stepName, Instant dueAt) implements RunFact {

    @Override
    public String type() {
      return "run.timer-started.v1";
    }
  }

  /**
   * O temporizador saiu antes de vencer: interrompido ({@code interrupted}),
   * com o caminho terminado ({@code path_ended}) ou encerrado por um Fim de
   * término ({@code terminated}). Sem tarefa, não há o que avisar ao
   * {@code task}; fica na linha do tempo da execução.
   */
  record TimerWithdrawn(Occurrence occurrence, String activationId,
      String reason) implements RunFact {

    @Override
    public String type() {
      return "run.timer-withdrawn.v1";
    }
  }

  /**
   * A espera por evento passou a esperar um sinal, sem tarefa (ADR 0043):
   * com o evento aguardado, quando o desenho o define, e o instante em que
   * vence, quando tem prazo; fica na linha do tempo da execução.
   */
  record SignalWaitStarted(Occurrence occurrence, String activationId,
      String step, String stepName, Optional<String> eventName,
      Optional<Instant> dueAt) implements RunFact {

    @Override
    public String type() {
      return "run.signal-wait-started.v1";
    }
  }

  /**
   * A espera por sinal saiu sem o sinal nem o vencimento: interrompida
   * ({@code interrupted}), com o caminho terminado ({@code path_ended}) ou
   * encerrada por um Fim de término ({@code terminated}); fica na linha do tempo
   * da execução.
   */
  record SignalWaitWithdrawn(Occurrence occurrence, String activationId,
      String reason) implements RunFact {

    @Override
    public String type() {
      return "run.signal-wait-withdrawn.v1";
    }
  }

  /**
   * A pessoa registrou um sinal para a espera ({@code signalId} é a
   * {@code Idempotency-Key} do pedido); é também o comando interno que leva o
   * sinal ao worker.
   */
  record SignalRequested(Occurrence occurrence, String activationId,
      String eventName, String signalId) implements RunFact {

    @Override
    public String type() {
      return "run.signal-requested.v1";
    }
  }

  /** O fato de um pedido sobre uma tarefa avulsa (ADR 0043). */
  sealed interface AboutAdHocActivity extends RunFact {

    /** O identificador do pedido, a {@code Idempotency-Key}. */
    String requestId();
  }

  /**
   * Quem conduz a execução pediu uma tarefa avulsa; é também o comando que
   * leva o pedido ao worker.
   */
  record AdHocActivityRequested(Occurrence occurrence, String requestId,
      String name, Optional<String> instructions, Optional<Instant> dueAt,
      TaskCandidates candidates) implements AboutAdHocActivity {

    @Override
    public String type() {
      return "run.ad-hoc-activity-requested.v1";
    }
  }

  /**
   * Quem conduz a execução pediu o cancelamento de uma tarefa avulsa aberta;
   * é também o comando que leva o pedido ao worker.
   */
  record AdHocActivityCancelRequested(Occurrence occurrence,
      String activationId, String requestId) implements AboutAdHocActivity {

    @Override
    public String type() {
      return "run.ad-hoc-activity-cancel-requested.v1";
    }
  }

  /**
   * O motor recusou o pedido sobre a tarefa avulsa, com o motivo; o pedido de
   * abrir traz o nome dela, e o de cancelar, a ativação. Fica na linha do
   * tempo da execução.
   */
  record AdHocActivityRejected(Occurrence occurrence, String requestId,
      Optional<String> name, Optional<String> activationId, String reason)
      implements
        AboutAdHocActivity {

    @Override
    public String type() {
      return "run.ad-hoc-activity-rejected.v1";
    }
  }

  /**
   * O motor recusou o sinal: a execução já tinha sido encerrada
   * ({@code run_closed}) ou a ativação já não esperava aquele sinal
   * ({@code activation_not_waiting}); fica na linha do tempo da execução.
   */
  record SignalRejected(Occurrence occurrence, String activationId,
      String eventName, String signalId, String reason) implements RunFact {

    @Override
    public String type() {
      return "run.signal-rejected.v1";
    }
  }

  /**
   * A etapa seguiu pelas saídas. {@code firing} são os instantes do relógio que
   * a decidiu, e falta na que outra coisa decidiu.
   */
  record StepDecided(Occurrence occurrence, Optional<String> activationId,
      String step, String stepName, List<String> exits,
      Optional<TimerFiring> firing) implements RunFact {

    public StepDecided {
      exits = List.copyOf(exits);
    }

    /** A decisão que não veio do relógio. */
    public StepDecided(Occurrence occurrence, Optional<String> activationId,
        String step, String stepName, List<String> exits) {
      this(occurrence, activationId, step, stepName, exits, Optional.empty());
    }

    @Override
    public String type() {
      return "run.step-decided.v1";
    }
  }

  record MilestoneRequested(Occurrence occurrence, String activationId,
      String cardId, String boardId, String milestone) implements RunFact {

    @Override
    public String type() {
      return "card.milestone-requested.v1";
    }
  }

  /**
   * NOTE: {@code result} é a resposta do {@code board} ({@code applied} ou
   * {@code refused}), com a coluna e, na recusa, o motivo, que a linha do
   * tempo mostra.
   */
  record MilestoneSettled(Occurrence occurrence, String activationId,
      String milestone, String result, String columnId,
      Optional<String> reason) implements RunFact {

    @Override
    public String type() {
      return "run.milestone-settled.v1";
    }
  }

  record CancellationRequested(Occurrence occurrence, Optional<String> reason)
      implements
        RunFact {

    @Override
    public String type() {
      return "run.cancel-requested.v1";
    }
  }

  record PauseRequested(Occurrence occurrence, Optional<String> reason)
      implements
        RunFact {

    @Override
    public String type() {
      return "run.pause-requested.v1";
    }
  }

  record ResumeRequested(Occurrence occurrence, Optional<String> reason)
      implements
        RunFact {

    @Override
    public String type() {
      return "run.resume-requested.v1";
    }
  }

  record RunPaused(Occurrence occurrence) implements RunFact {

    @Override
    public String type() {
      return "run.paused.v1";
    }
  }

  record RunResumed(Occurrence occurrence) implements RunFact {

    @Override
    public String type() {
      return "run.resumed.v1";
    }
  }

  /**
   * A execução fechou. {@code termination} é o Fim de término que a encerrou,
   * e falta quando os caminhos acabaram sozinhos ou quando ela não concluiu.
   */
  record RunClosed(Occurrence occurrence, String cardId, String boardId,
      String cause, Optional<Outcome> outcome, Optional<String> reason,
      Optional<Termination> termination) implements RunFact {

    /** O fechamento sem Fim de término. */
    public RunClosed(Occurrence occurrence, String cardId, String boardId,
        String cause, Optional<Outcome> outcome, Optional<String> reason) {
      this(occurrence, cardId, boardId, cause, outcome, reason,
          Optional.empty());
    }

    @Override
    public String type() {
      return "run.closed.v1";
    }
  }

  /**
   * Um Fim de término encerrou o nível dele, o processo inteiro ou um
   * subprocesso, com o que ele deixou sem terminar. No processo inteiro sai
   * logo antes do {@link RunClosed}; fica na linha do tempo da execução.
   */
  record ScopeTerminated(Occurrence occurrence, Termination by,
      TerminatedScope scope) implements AboutProcessEvent {

    @Override
    public String type() {
      return "run.scope-terminated.v1";
    }
  }

  record DecisionRejected(Occurrence occurrence, String taskId, String reason,
      Optional<String> message) implements RunFact {

    @Override
    public String type() {
      return "run.decision-rejected.v1";
    }
  }

  /**
   * A etapa de uma tarefa fechou sem a decisão da pessoa, com o motivo: um dos
   * de {@link InterpreterEffect.StepWithdrawn.Reason}, ou o prazo da tarefa,
   * que levou a etapa ao caminho de vencimento ({@code expired}).
   */
  record TaskWithdrawn(Occurrence occurrence, String taskId,
      String activationId, String reason) implements RunFact {

    @Override
    public String type() {
      return "task.withdrawn.v1";
    }
  }

  /** O fato da repetição de uma etapa, do começo ao fim. */
  sealed interface AboutRepetition extends RunFact {
  }

  record RepetitionStarted(Occurrence occurrence, String step,
      String stepName, String mode, int instancesToGenerate)
      implements
        AboutRepetition {

    @Override
    public String type() {
      return "run.repetition-started.v1";
    }
  }

  /**
   * NOTE: a repetição em curso na execução cancelada ou que falhou não grava o
   * fim: o encerramento da execução já o diz.
   */
  record RepetitionEnded(Occurrence occurrence, String step, String stepName,
      String mode, int created, int completed, int terminated, String ending)
      implements
        AboutRepetition {

    @Override
    public String type() {
      return "run.repetition-ended.v1";
    }
  }

  record RepetitionProblem(Occurrence occurrence, String step,
      String stepName, String expression, String message)
      implements
        AboutRepetition {

    @Override
    public String type() {
      return "run.repetition-problem.v1";
    }
  }
}
