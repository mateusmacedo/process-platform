import type { BoardCommands } from './board-commands';
import type { BoardIntent, IntentOutcome } from './store/board-intents';
import type { BoardCommandStore } from './store/board-store';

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

/** Os comandos do processo do card que são do `board`: o início à mão e a delegação da etapa a um card filho. */
export type ServiceProcessCommands = Pick<
  BoardCommands,
  'startRun' | 'delegateTask'
>;

/**
 * Os comandos do processo do card no serviço `board`; a execução em si (decidir, cancelar, pausar e retomar) é do
 * `run` e do `task`, chamados pela seção de processo do card.
 */
export function serviceProcessCommands(
  sender: IntentSender,
): ServiceProcessCommands {
  return {
    startRun: async ({ cardId, bindingKey }) => {
      const outcome = await sendIntent({
        sender,
        intent: { kind: 'start-run', cardId, bindingKey },
      });
      return outcome.kind === 'done';
    },
    delegateTask: async ({ cardId, taskId }) => {
      const outcome = await sendIntent({
        sender,
        intent: { kind: 'delegate-task', cardId, taskId },
      });
      return outcome.kind === 'done' ? outcome.createdId : undefined;
    },
  };
}
