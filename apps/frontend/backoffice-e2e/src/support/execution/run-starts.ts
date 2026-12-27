import { currentBindings } from '../board-service/bindings';
import { admit, placeNewCard } from '../board-service/card-placement';
import { startReservedRun, withReservedRun } from '../board-service/card-runs';
import type { BindingRecord, BoardRecord } from '../board-service/records';
import type { StartStateReport } from './start-states';
import type { ExecutionWorld } from './world';

const SYSTEM_ACTOR = 'system';

export interface StartOccurrence {
  /** A chave do vínculo por evento em uso, em qualquer quadro. */
  readonly bindingKey: string;
  /** O nome do Início que o evento disparou, como o desenho o escreve. */
  readonly startName: string;
  /** O título do card que nasce, que o pedido do início traz. */
  readonly cardTitle: string;
}

export interface OccurredStart {
  readonly cardId: string;
  readonly runId: string;
}

interface EventBinding {
  readonly board: BoardRecord;
  readonly binding: BindingRecord;
}

/**
 * Os Inícios por evento, que o teste dispara sem passar pela tela, como o tempo, o sinal e a mensagem fariam: o card
 * nasce na coluna do vínculo, criado pelo sistema, e a execução começa nele pelo Início do evento.
 */
export class RunStarts {
  private readonly world: ExecutionWorld;

  constructor(world: ExecutionWorld) {
    this.world = world;
  }

  /** O que o motor calcularia de um Início inscrito: o próximo disparo, o problema ou a última ocorrência. */
  report(state: StartStateReport): void {
    this.world.startStates.report(state);
  }

  occur({ bindingKey, startName, cardTitle }: StartOccurrence): OccurredStart {
    const { board: boardWorld } = this.world;
    const { board, binding } = this.eventBinding(bindingKey);
    const start = binding.trigger.starts?.find(
      ({ name }) => name === startName,
    );
    if (start === undefined) {
      throw new Error(
        `O vínculo ${bindingKey} não espera o Início "${startName}".`,
      );
    }
    const column = boardWorld.column({
      board,
      columnId: binding.trigger.columnId,
    });
    admit({ world: boardWorld, board, column });
    const card = placeNewCard({
      world: boardWorld,
      board,
      columnId: column.id,
      title: cardTitle,
      actor: SYSTEM_ACTOR,
    });
    const saved = boardWorld.saveCard({
      ...withReservedRun({ card, binding }),
      revision: card.revision + 1,
    });
    startReservedRun({
      world: boardWorld,
      card: saved,
      binding,
      trigger: 'event',
      start,
    });
    const runId = saved.run?.runId ?? '';
    this.report({
      bindingKey,
      startName,
      lastOccurrence: { occurredAt: new Date().toISOString(), runId },
    });
    return { cardId: saved.id, runId };
  }

  private eventBinding(bindingKey: string): EventBinding {
    for (const board of this.world.board.boards) {
      const binding = currentBindings(board).find(
        (candidate) =>
          candidate.bindingKey === bindingKey &&
          candidate.trigger.kind === 'event',
      );
      if (binding !== undefined) {
        return { board, binding };
      }
    }
    throw new Error(`Nenhum quadro tem o vínculo por evento ${bindingKey}.`);
  }
}
