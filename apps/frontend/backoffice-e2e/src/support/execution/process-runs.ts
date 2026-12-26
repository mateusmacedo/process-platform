import { currentBindings } from '../board-service/bindings';
import { startReservedRun, withReservedRun } from '../board-service/card-runs';
import type {
  ExecutionPort,
  MilestoneSettlement,
  ProcessStartRecord,
  ProcessTask,
  ProcessVersionRef,
  RunReservation,
} from '../board-service/execution-port';
import { completeChild, failChild } from './child-runs';
import {
  type StoppedCycle,
  stopCycle,
  throwUncaughtError,
  type UncaughtError,
} from './error-events';
import { requestResolution } from './incident-resolution';
import type { ResolutionRequest } from './incident-resolution-rules';
import { expireCapacityWaitWithIncident } from './incidents';
import { reachSafePoint } from './interventions';
import {
  type MessagePublication,
  publishMessage,
  receiveMessage,
} from './message-delivery';
import { startsOfDocument } from './process-starts';
import type {
  CandidateRecord,
  CorrelationKeyRecord,
  IncidentRecord,
  JsonObject,
  RunLifecycle,
  TaskRecord,
} from './records';
import { RunActivities } from './run-activities';
import { RunBoundaries } from './run-boundaries';
import { beginRun, settleWaitingMilestone } from './run-entries';
import type { RunScript } from './run-scripts';
import { RunStarts } from './run-starts';
import { type RunTerminationRequest, terminateRun } from './run-termination';
import { type StoppedScript, stopScript } from './script-stops';
import { assignCandidates, claimTask } from './task-claims';
import { decideTask } from './task-decisions';
import { expireTask } from './task-expiry';
import { isDue } from './task-rules';
import { elapseTimer, receiveSignal } from './waits';
import type { ExecutionWorld, IncidentOf } from './world';

export interface CardRunStart {
  readonly cardId: string;
  readonly bindingKey: string;
}

export interface TaskOfStep {
  readonly cardId: string;
  readonly stepName: string;
}

export interface ClaimBy {
  readonly taskId: string;
  /** A pessoa que assume, sem passar pela tela: outra pessoa, para o teste da tarefa já assumida. */
  readonly personId: string;
}

export interface AssignmentOf {
  readonly taskId: string;
  /** A lista inteira, que substitui a que a tarefa tinha. */
  readonly candidates: readonly CandidateRecord[];
}

export interface ActivationOfStep {
  readonly runId: string;
  readonly stepName: string;
}

export interface ActivationOf {
  readonly runId: string;
  readonly activationId: string;
}

export interface SignalElsewhere extends ActivationOf {
  readonly eventName: string;
}

export interface MessageElsewhere extends ActivationOf {
  readonly messageName: string;
}

export interface TaskCompletion {
  readonly taskId: string;
  /** Os valores dos campos, pelo id de cada um. */
  readonly values: JsonObject;
}

export interface CorrelatedRun {
  readonly runId: string;
  /** As chaves inteiras, que substituem as que a execução tinha. */
  readonly keys: readonly CorrelationKeyRecord[];
}

export interface ResolveElsewhere extends IncidentOf {
  readonly request: ResolutionRequest;
}

/**
 * O `run` e o `task` simulados num teste, como o `board` e o teste os veem: o roteiro de cada processo, os inícios
 * segurados e o que o teste lê para esperar o efeito de uma ação da tela.
 */
export class ProcessRuns implements ExecutionPort {
  readonly world: ExecutionWorld;
  /** As atividades automáticas em curso: o teste as conclui, as falha ou as retira (veja `RunActivities`). */
  readonly activities: RunActivities;
  /** Os eventos de borda que disparam sem a tela: o tempo e a falha capturada (veja `RunBoundaries`). */
  readonly boundaries: RunBoundaries;
  /** Os Inícios por evento que disparam sem a tela: o card nasce e a execução começa nele (veja `RunStarts`). */
  readonly starts: RunStarts;

  constructor(world: ExecutionWorld) {
    this.world = world;
    this.activities = new RunActivities(world);
    this.boundaries = new RunBoundaries(world);
    this.starts = new RunStarts(world);
  }

  readonly startRun = (reservation: RunReservation): void => {
    if (this.world.holdsStarts) {
      this.world.holdStart(reservation);
      return;
    }
    beginRun({ world: this.world, reservation });
  };

  readonly task = (taskId: string): ProcessTask | undefined => {
    const task = this.world.findTask(taskId);
    if (task === undefined) {
      return undefined;
    }
    const needsInput =
      task.resolution === 'choose' ||
      task.fields.some((field) => field.required);
    return {
      taskId: task.taskId,
      runId: task.runId,
      cardId: task.cardId,
      stepName: task.stepName,
      state: task.state,
      needsInput,
    };
  };

  /**
   * O card filho chegou à conclusão: o `task` conclui a etapa que não pede dados, como a conclusão pedida pelo card; a
   * tarefa com o prazo vencido fica como está.
   */
  readonly completeByChild = (taskId: string): void => {
    const task = this.task(taskId);
    const record = this.world.findTask(taskId);
    const skipped =
      task === undefined ||
      record === undefined ||
      task.state !== 'open' ||
      task.needsInput ||
      isDue(record);
    if (skipped) {
      return;
    }
    decideTask({
      world: this.world,
      taskId,
      asked: {
        action: 'complete',
        exits: [],
        values: {},
        note: null,
        exception: null,
      },
    });
  };

  /** O card entrou na coluna do marco que esperava vaga: o `run` recebe o marco aplicado e segue o roteiro. */
  readonly settleMilestone = (settlement: MilestoneSettlement): void => {
    settleWaitingMilestone({ world: this.world, ...settlement });
  };

  /** Os Inícios da versão, lidos do desenho publicado; vazio quando ela não existe. */
  readonly startsOf = ({
    processId,
    version,
  }: ProcessVersionRef): readonly ProcessStartRecord[] => {
    const published = this.world.processes
      .find(processId)
      ?.versions.find(({ number }) => number === version);
    return published === undefined ? [] : startsOfDocument(published.document);
  };

  /** O caminho chega a um Fim de erro que nenhuma borda captura: a etapa espera em "Intervenções". */
  throwUncaughtError(error: UncaughtError): IncidentRecord {
    return throwUncaughtError({ ...error, world: this.world });
  }

  /** O ciclo sem Laço passa do máximo de voltas: a Convergência em que a volta entra espera em "Intervenções". */
  stopCycle(cycle: StoppedCycle): IncidentRecord {
    return stopCycle({ ...cycle, world: this.world });
  }

  /** O script do bloco falha: a etapa espera em "Intervenções", com os resultados declarados para informar. */
  stopScript(script: StoppedScript): IncidentRecord {
    return stopScript({ ...script, world: this.world });
  }

  /** Define o caminho das execuções do processo (veja `RunScript`); vale para as que começarem depois. */
  script(script: RunScript): void {
    this.world.script(script);
  }

  /** Segura os próximos inícios: o card fica reservado, e o `run` responde `404` à execução até `releaseStarts`. */
  holdStarts(): void {
    this.world.holdStarts();
  }

  /** Começa as execuções seguradas, na ordem em que foram pedidas. */
  releaseStarts(): void {
    for (const reservation of this.world.takeHeldStarts()) {
      beginRun({ world: this.world, reservation });
    }
  }

  /**
   * Reserva e começa uma execução no card pelo vínculo em uso, como o início à mão do `board`, sem passar pela tela:
   * para o teste que precisa de uma execução pronta antes do `goto`.
   */
  startOnCard({ cardId, bindingKey }: CardRunStart): string {
    const { board } = this.world;
    const card = board.card({ workspaceId: this.world.workspaceId, cardId });
    const boardRecord = board.boardOf(card);
    const binding = currentBindings(boardRecord).find(
      (candidate) => candidate.bindingKey === bindingKey,
    );
    if (binding === undefined) {
      throw new Error(`O quadro não tem o vínculo ${bindingKey} em uso.`);
    }
    const saved = board.saveCard({
      ...withReservedRun({ card, binding }),
      revision: card.revision + 1,
    });
    startReservedRun({ world: board, card: saved, binding, trigger: 'manual' });
    return saved.run?.runId ?? '';
  }

  /** Os nomes das etapas do card que esperam uma pessoa. */
  openStepNames(cardId: string): readonly string[] {
    return this.world.openStepNames(cardId);
  }

  /** O id da última tarefa da etapa no card, para os ajudantes abaixo e as leituras do teste. */
  taskIdOf({ cardId, stepName }: TaskOfStep): string {
    const found = this.world.tasks
      .filter((task) => task.cardId === cardId && task.stepName === stepName)
      .at(-1);
    if (found === undefined) {
      throw new Error(`O card ${cardId} não tem tarefa na etapa ${stepName}.`);
    }
    return found.taskId;
  }

  /** A tarefa como o `task` a guarda agora, para o teste esperar o efeito de uma ação com `expect.poll`. */
  taskById(taskId: string): TaskRecord {
    return this.world.task(taskId);
  }

  /** Outra pessoa assume a tarefa, sem passar pela tela, com as regras do `task` (a pessoa precisa responder por ela). */
  claimAs({ taskId, personId }: ClaimBy): TaskRecord {
    const member = this.world.board.members.find(
      (candidate) => candidate.personId === personId,
    );
    return claimTask({
      world: this.world,
      taskId,
      caller: {
        personId,
        permissions: new Set(),
        roles: new Set(member?.roles ?? []),
      },
    });
  }

  /** Troca os candidatos da tarefa, sem passar pela tela, como a reatribuição de quem distribui as tarefas. */
  assign({ taskId, candidates }: AssignmentOf): TaskRecord {
    return assignCandidates({ world: this.world, taskId, candidates });
  }

  /**
   * O prazo da tarefa venceu, e o temporizador do `run` disparou: a tarefa fica vencida (`task.withdrawn.v1` com o
   * motivo `expired`), e o `run` faz o que o bloco manda em `onExpiry`: sem política, a execução segue para a parada
   * seguinte do roteiro, que faz o papel do caminho "Prazo expirado"; com `open-incident`, a etapa para num incidente
   * (`task-expired`); com `reassign`, a etapa abre de novo.
   */
  expire(taskId: string): TaskRecord {
    return expireTask({ world: this.world, taskId });
  }

  /**
   * O prazo da espera por vaga do card venceu: o `board` marca a falha no card e o `run` abre o incidente
   * (`capacity-expired`) na etapa que esperava o marco; o "Tentar de novo" do quadro deixa de soltar o processo, que
   * espera a resolução.
   */
  expireCapacityWait(cardId: string): void {
    expireCapacityWaitWithIncident({ world: this.world, cardId });
  }

  /** O id do último incidente da etapa na execução, para as leituras do teste e para `resolveElsewhere`. */
  incidentIdOf({ runId, stepName }: ActivationOfStep): string {
    const found = this.world.incidents
      .filter(
        (incident) =>
          incident.runId === runId && incident.stepName === stepName,
      )
      .at(-1);
    if (found === undefined) {
      throw new Error(
        `A execução ${runId} não tem incidente na etapa ${stepName}.`,
      );
    }
    return found.incidentId;
  }

  /** O id da filha que a etapa da mãe espera agora, para o teste abrir a execução dela e fechá-la. */
  childRunIdOf({ runId, stepName }: ActivationOfStep): string {
    const found = this.world
      .run(runId)
      .activations.find(
        (activation) =>
          activation.stepName === stepName &&
          activation.childRunId !== undefined,
      );
    if (found?.childRunId === undefined) {
      throw new Error(
        `A execução ${runId} não espera uma execução filha na etapa ${stepName}.`,
      );
    }
    return found.childRunId;
  }

  /** A filha concluiu, sem passar pela tela: a mãe segue com a saída da etapa (`run.child-closed.v1` e a decisão). */
  completeChild(childRunId: string): void {
    completeChild({ world: this.world, run: this.world.run(childRunId) });
  }

  /** A filha falhou, sem passar pela tela: a mãe abre o incidente `child-failed` na etapa que a esperava. */
  failChild(childRunId: string): void {
    failChild({ world: this.world, run: this.world.run(childRunId) });
  }

  /** O incidente como o `run` o guarda agora, para o teste esperar o efeito de uma ação com `expect.poll`. */
  incidentById({ runId, incidentId }: IncidentOf): IncidentRecord {
    return this.world.incident({ runId, incidentId });
  }

  /** Outra pessoa resolve o incidente, sem passar pela tela, com as regras do `run`: para o teste da tela desatualizada. */
  resolveElsewhere({ runId, incidentId, request }: ResolveElsewhere): void {
    requestResolution({ world: this.world, runId, incidentId, request });
  }

  /** A situação da última execução do card; `undefined` sem nenhuma. */
  lifecycleOf(cardId: string): RunLifecycle | undefined {
    return this.world.lifecycleOf(cardId);
  }

  /** Os tipos dos fatos da linha do tempo da execução, do mais recente ao mais antigo, para o teste conferir o que o motor gravou. */
  timelineTypes(runId: string): readonly string[] {
    return this.world.timeline(runId).map((entry) => entry.type);
  }

  /**
   * Segura as próximas pausas no pedido: a execução fica ativa, com `pending.kind: pause`, e a tela mostra "Pausa
   * solicitada" até `reachSafePoint`. Sem isto, o motor simulado pausa na hora, como quando nada atrasa o ponto seguro.
   */
  holdPauses(): void {
    this.world.holdPauses();
  }

  /** As etapas em curso chegaram ao ponto seguro: a pausa pedida vira `paused`, com o `run.paused.v1`. */
  reachSafePoint(runId: string): void {
    reachSafePoint({ world: this.world, runId });
  }

  /** O id da última ativação da etapa na execução, para `elapse` e `signalElsewhere` e as leituras do teste. */
  activationIdOf({ runId, stepName }: ActivationOfStep): string {
    const found = this.world
      .run(runId)
      .activations.filter((activation) => activation.stepName === stepName)
      .at(-1);
    if (found === undefined) {
      throw new Error(
        `A execução ${runId} não tem a etapa ${stepName} em curso.`,
      );
    }
    return found.activationId;
  }

  /** O temporizador venceu, e o `run` segue a etapa para a parada seguinte do roteiro (a ativação `time` sai). */
  elapse({ runId, activationId }: ActivationOf): void {
    elapseTimer({ world: this.world, runId, activationId });
  }

  /** Outra pessoa registra o sinal, sem passar pela tela, com as regras do `run`: para o teste da tela já desatualizada. */
  signalElsewhere({ runId, activationId, eventName }: SignalElsewhere): void {
    receiveSignal({ world: this.world, runId, activationId, eventName });
  }

  /** Outra pessoa registra a mensagem, sem dados e sem passar pela tela, com as regras do `run`. */
  messageElsewhere(message: MessageElsewhere): void {
    receiveMessage({ ...message, world: this.world, values: {} });
  }

  /** Outro sistema publica a mensagem pelo nome: ela chega a todas as esperas que casam pelos dados do processo. */
  publishMessage(message: Omit<MessagePublication, 'world'>): void {
    publishMessage({ ...message, world: this.world });
  }

  /** Outra pessoa conclui a tarefa com os dados, sem passar pela tela, com as regras do `task`. */
  completeElsewhere({ taskId, values }: TaskCompletion): void {
    decideTask({
      world: this.world,
      taskId,
      asked: {
        action: 'complete',
        exits: [],
        values,
        note: null,
        exception: null,
      },
    });
  }

  /**
   * Um caminho chegou a um Fim com término: as etapas em curso saem com o motivo `terminated`, e a execução fecha na hora
   * com o desfecho dele (`run.scope-terminated.v1` e `run.closed.v1`).
   */
  terminate(termination: RunTerminationRequest): void {
    terminateRun({ ...termination, world: this.world });
  }

  /** O que as mensagens de antes deixaram nas chaves de correlação da execução, sem passar pela tela. */
  correlate({ runId, keys }: CorrelatedRun): void {
    const run = this.world.run(runId);
    this.world.saveRun({ ...run, correlationKeys: keys });
  }
}
