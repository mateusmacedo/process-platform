import type { BoardCommands, DelegateStepChange } from './board-commands';
import type { BoardPair } from './model/activity-changes';
import { type Board, findCard } from './model/board';
import {
  advanceProcess,
  type ProcessChange,
  removeProcess,
  startProcess,
} from './model/process-run';
import { delegateStep, resolveDelegatedStep } from './model/step-delegation';
import type { BoardIntent, IntentOutcome } from './store/board-intents';
import type { BoardCommandStore } from './store/board-store';
import {
  settleTransition,
  transitionIntents,
} from './store/transition-intents';

/** Quem envia as intenções e para onde vai a recusa. */
export interface IntentSender {
  readonly store: Pick<BoardCommandStore, 'send' | 'snapshot'>;
  readonly refuse: (text: string) => void;
}

/** Envia a intenção e avisa a recusa. */
export async function sendIntent(
  sender: IntentSender,
  intent: BoardIntent,
): Promise<IntentOutcome> {
  const outcome = await sender.store.send(intent);
  if (outcome.kind === 'refused') {
    sender.refuse(outcome.message);
  }
  return outcome;
}

/** Envia as intenções uma depois da outra; para na primeira recusa e devolve o motivo dela. */
async function sendInOrder(
  sender: IntentSender,
  intents: readonly BoardIntent[],
): Promise<string | undefined> {
  for (const intent of intents) {
    const outcome = await sender.store.send(intent);
    if (outcome.kind === 'refused') {
      return outcome.message;
    }
  }
  return undefined;
}

export type ProcessCommands = Pick<
  BoardCommands,
  | 'startProcess'
  | 'advanceProcess'
  | 'removeProcess'
  | 'delegateStep'
  | 'resolveDelegatedStep'
>;

export interface ServiceProcessCommandsParams {
  readonly sender: IntentSender;
  /** O quadro como está na tela agora. */
  readonly board: Board;
}

export interface ServiceProcess {
  readonly commands: ProcessCommands;
  /** Leva ao serviço o que uma mudança da pessoa provocou no motor do navegador (início automático, marcos). */
  readonly react: (pair: BoardPair) => void;
}

/** Id provisório do card filho, só para saber em que coluna e com que título o motor o criaria. */
const PENDING_CHILD_ID = 'pending-child';

/**
 * O processo do card sobre o quadro que vive no serviço `board`: o motor do navegador calcula a execução, como antes,
 * e o que ele mudou vira comandos dos campos de transição, de movimento e de criação de card.
 */
export function serviceProcessCommands(
  params: ServiceProcessCommandsParams,
): ServiceProcess {
  const { sender, board } = params;

  function settledFrom(after: Board, at: string): Board {
    return settleTransition({ before: board, after, at });
  }

  async function apply(
    change: (current: Board) => ProcessChange,
  ): Promise<string | undefined> {
    const result = change(board);
    if (!result.ok) {
      return result.message;
    }
    const settled = settledFrom(result.board, new Date().toISOString());
    const intents = transitionIntents({ before: board, after: settled });
    return sendInOrder(sender, intents);
  }

  async function delegate(
    change: DelegateStepChange,
  ): Promise<string | undefined> {
    const at = new Date().toISOString();
    const preview = delegateStep({
      board,
      ...change,
      newId: PENDING_CHILD_ID,
      at,
    });
    if (!preview.ok) {
      sender.refuse(preview.message);
      return undefined;
    }
    const child = findCard({
      lanes: preview.board.lanes,
      cardId: PENDING_CHILD_ID,
    });
    if (!child) {
      return undefined;
    }
    const outcome = await sendIntent(sender, {
      kind: 'add-card',
      columnId: child.lane.id,
      title: child.card.title,
      parentId: change.cardId,
    });
    const createdId = outcome.kind === 'done' ? outcome.createdId : undefined;
    if (createdId === undefined) {
      return undefined;
    }
    const result = delegateStep({ board, ...change, newId: createdId, at });
    if (!result.ok) {
      sender.refuse(result.message);
      return createdId;
    }
    const intents = transitionIntents({
      before: board,
      after: settledFrom(result.board, at),
      createdIds: new Set([createdId]),
    });
    const refusal = await sendInOrder(sender, intents);
    if (refusal !== undefined) {
      sender.refuse(refusal);
    }
    return createdId;
  }

  return {
    commands: {
      startProcess: (change) => {
        const at = new Date().toISOString();
        return apply((current) =>
          startProcess({ board: current, ...change, at }),
        );
      },
      advanceProcess: (change) => {
        const at = new Date().toISOString();
        return apply((current) =>
          advanceProcess({ board: current, ...change, at }),
        );
      },
      resolveDelegatedStep: (change) => {
        const at = new Date().toISOString();
        return apply((current) =>
          resolveDelegatedStep({ board: current, ...change, at }),
        );
      },
      removeProcess: (cardId) => {
        const after = removeProcess({ board, cardId });
        const intents = transitionIntents({ before: board, after });
        void sendInOrder(sender, intents).then((refusal) => {
          if (refusal !== undefined) {
            sender.refuse(refusal);
          }
        });
      },
      delegateStep: delegate,
    },
    react: (pair) => {
      const settled = settleTransition({
        ...pair,
        at: new Date().toISOString(),
      });
      const intents = transitionIntents({ before: pair.after, after: settled });
      void sendInOrder(sender, intents).then((refusal) => {
        if (refusal !== undefined) {
          sender.refuse(refusal);
        }
      });
    },
  };
}
