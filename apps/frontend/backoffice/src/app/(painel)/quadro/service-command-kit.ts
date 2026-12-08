import { type Board, type BoardCard, findCard } from './model/board';
import { type IntentSender, sendIntent } from './service-process-commands';
import type { BoardIntent } from './store/board-intents';

/** O que os comandos de cada papel usam para mandar as intenções ao serviço `board`. */
export interface ServiceCommandKit {
  /** O quadro como está na tela agora. */
  readonly board: Board;
  readonly sender: IntentSender;
  /** Manda sem esperar; a recusa chega pelo aviso do quadro. */
  readonly fire: (intent: BoardIntent) => void;
  /** Manda e espera o id do que a intenção criou; `undefined` quando o serviço recusa. */
  readonly create: (intent: BoardIntent) => Promise<string | undefined>;
}

export interface CommandKitParams {
  readonly board: Board;
  readonly sender: IntentSender;
}

export function createCommandKit(params: CommandKitParams): ServiceCommandKit {
  const { board, sender } = params;
  return {
    board,
    sender,
    fire: (intent) => {
      void sendIntent({ sender, intent });
    },
    create: async (intent) => {
      const outcome = await sendIntent({ sender, intent });
      return outcome.kind === 'done' ? outcome.createdId : undefined;
    },
  };
}

/**
 * O texto digitado num título ou nome, sem os espaços das pontas; o que está em branco fica sem valor, porque o vazio
 * não chega ao quadro.
 */
export function typedText(text: string | undefined): string | undefined {
  const trimmed = text?.trim();
  if (!trimmed) {
    return undefined;
  }
  return trimmed;
}

export interface CardLookup {
  readonly board: Board;
  readonly cardId: string;
}

export function cardOf({ board, cardId }: CardLookup): BoardCard | undefined {
  return findCard({ lanes: board.lanes, cardId })?.card;
}
