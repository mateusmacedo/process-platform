import { currentBindings } from '../board-service/bindings';
import { startReservedRun, withReservedRun } from '../board-service/card-runs';
import type {
  ExecutionPort,
  ProcessTask,
  RunReservation,
} from '../board-service/execution-port';
import type { RunLifecycle } from './records';
import { beginRun } from './run-flow';
import type { RunScript } from './run-scripts';
import { decideTask } from './task-decisions';
import type { ExecutionWorld } from './world';

export interface CardRunStart {
  readonly cardId: string;
  readonly bindingKey: string;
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

  /** O card filho chegou à conclusão: o `task` conclui a etapa que não pede dados, como a conclusão pedida pelo card. */
  readonly completeByChild = (taskId: string): void => {
    const task = this.task(taskId);
    if (task === undefined || task.state !== 'open' || task.needsInput) {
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

  /** A situação da última execução do card; `undefined` sem nenhuma. */
  lifecycleOf(cardId: string): RunLifecycle | undefined {
    return this.world.lifecycleOf(cardId);
  }
}
