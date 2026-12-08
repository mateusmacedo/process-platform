import type { BoardCommands } from './board-commands';
import type { BoardPair } from './model/activity-changes';
import { type Board, findCard } from './model/board';
import {
  advanceProcess,
  type ProcessChange,
  removeProcess,
  startProcess,
} from './model/process-run';
import { delegateStep, resolveDelegatedStep } from './model/step-delegation';
import type { DelegateStepChange } from './process-changes';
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

export interface SendIntentParams {
  readonly sender: IntentSender;
  readonly intent: BoardIntent;
}

/** Envia a intenção e avisa a recusa. */
export async function sendIntent({
  sender,
  intent,
}: SendIntentParams): Promise<IntentOutcome> {
  const outcome = await sender.store.send(intent);
  if (outcome.kind === 'refused') {
    sender.refuse(outcome.message);
  }
  return outcome;
}

interface SendInOrderParams {
  readonly sender: IntentSender;
  readonly intents: readonly BoardIntent[];
}

/** Envia as intenções uma depois da outra; para na primeira recusa e devolve o motivo dela. */
async function sendInOrder({
  sender,
  intents,
}: SendInOrderParams): Promise<string | undefined> {
  for (const intent of intents) {
    const outcome = await sender.store.send(intent);
    if (outcome.kind === 'refused') {
      return outcome.message;
    }
  }
  return undefined;
}

/** Envia as intenções em ordem, sem esperar, e avisa a recusa quando ela vier. */
function sendReportingRefusal(params: SendInOrderParams): void {
  void sendInOrder(params).then((refusal) => {
    if (refusal !== undefined) {
      params.sender.refuse(refusal);
    }
  });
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

interface ProcessChangeParams extends ServiceProcessCommandsParams {
  readonly change: (current: Board) => ProcessChange;
}

/** Calcula a mudança no motor do navegador e envia ao serviço o que ela mudou; devolve o motivo da recusa. */
async function applyProcessChange({
  sender,
  board,
  change,
}: ProcessChangeParams): Promise<string | undefined> {
  const result = change(board);
  if (!result.ok) {
    return result.message;
  }
  const settled = settleTransition({
    before: board,
    after: result.board,
    at: new Date().toISOString(),
  });
  const intents = transitionIntents({ before: board, after: settled });
  return sendInOrder({ sender, intents });
}

interface DelegateParams extends ServiceProcessCommandsParams {
  readonly change: DelegateStepChange;
}

/**
 * Delega a etapa a um card filho: cria o filho na coluna e com o título que o motor daria, e depois envia o que a
 * delegação mudou, já com o id que o serviço deu ao filho. Devolve esse id.
 */
async function delegateToChild({
  sender,
  board,
  change,
}: DelegateParams): Promise<string | undefined> {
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
  const outcome = await sendIntent({
    sender,
    intent: {
      kind: 'add-card',
      columnId: child.lane.id,
      title: child.card.title,
      parentId: change.cardId,
    },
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
    after: settleTransition({ before: board, after: result.board, at }),
    createdIds: new Set([createdId]),
  });
  const refusal = await sendInOrder({ sender, intents });
  if (refusal !== undefined) {
    sender.refuse(refusal);
  }
  return createdId;
}

/**
 * O processo do card sobre o quadro que vive no serviço `board`: o motor do navegador calcula a execução, como antes,
 * e o que ele mudou vira comandos dos campos de transição, de movimento e de criação de card.
 */
export function serviceProcessCommands(
  params: ServiceProcessCommandsParams,
): ServiceProcess {
  const { sender, board } = params;
  const apply = (change: ProcessChangeParams['change']) =>
    applyProcessChange({ sender, board, change });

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
        sendReportingRefusal({ sender, intents });
      },
      delegateStep: (change) => delegateToChild({ sender, board, change }),
    },
    react: (pair) => {
      const settled = settleTransition({
        ...pair,
        at: new Date().toISOString(),
      });
      const intents = transitionIntents({ before: pair.after, after: settled });
      sendReportingRefusal({ sender, intents });
    },
  };
}
