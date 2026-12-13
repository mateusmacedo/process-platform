import { currentBindings } from '../board-service/bindings';
import { startReservedRun, withReservedRun } from '../board-service/card-runs';
import type {
  ExecutionPort,
  MilestoneSettlement,
  ProcessTask,
  RunReservation,
} from '../board-service/execution-port';
import type { AssigneeRecord, RunLifecycle, TaskRecord } from './records';
import { beginRun, resolveStep, settleWaitingMilestone } from './run-flow';
import type { RunScript } from './run-scripts';
import { assignTask, claimTask } from './task-claims';
import { decideTask } from './task-decisions';
import { isDue } from './task-rules';
import type { ExecutionWorld } from './world';

const EXPIRED_EXIT = 'expired';
/**
 * WHY: a tarefa final não muda com o vencimento, como no `task`; a decidida também não, porque o `run` simulado já
 * aplicou a decisão e a etapa não está mais em curso.
 */
const WITHDRAWABLE: ReadonlySet<TaskRecord['state']> = new Set([
  'open',
  'blocked',
]);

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
  readonly assignee: AssigneeRecord;
}

/**
 * O `run` e o `task` simulados num teste, como o `board` e o teste os veem: o roteiro de cada processo, os inícios
 * segurados e o que o teste lê para esperar o efeito de uma ação da tela.
 */
export class ProcessRuns implements ExecutionPort {
  readonly world: ExecutionWorld;

  constructor(world: ExecutionWorld) {
    this.world = world;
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

  /** Troca o responsável da tarefa, sem passar pela tela, como a reatribuição de quem distribui as tarefas. */
  assign({ taskId, assignee }: AssignmentOf): TaskRecord {
    return assignTask({ world: this.world, taskId, assignee });
  }

  /**
   * O prazo da tarefa venceu, e o temporizador do `run` disparou: a tarefa fica vencida (`task.withdrawn.v1` com o
   * motivo `expired`), e a execução segue para a parada seguinte do roteiro, que faz o papel do caminho "Prazo
   * expirado".
   */
  expire(taskId: string): TaskRecord {
    const task = this.world.task(taskId);
    if (!WITHDRAWABLE.has(task.state)) {
      return task;
    }
    const expired = this.world.saveTask({ ...task, state: 'expired' });
    const run = this.world.run(task.runId);
    this.world.record({
      run,
      type: 'task.withdrawn.v1',
      body: { taskId, step: task.step, reason: EXPIRED_EXIT },
      actor: 'system',
    });
    resolveStep({
      world: this.world,
      run,
      task: expired,
      exits: [EXPIRED_EXIT],
    });
    return expired;
  }

  /** A situação da última execução do card; `undefined` sem nenhuma. */
  lifecycleOf(cardId: string): RunLifecycle | undefined {
    return this.world.lifecycleOf(cardId);
  }
}
