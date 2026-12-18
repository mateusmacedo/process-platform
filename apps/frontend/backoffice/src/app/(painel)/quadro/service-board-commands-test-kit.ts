import type { BoardCommands } from './board-commands';
import type { Board } from './model/board';
import { createBoard } from './model/board-state';
import { serviceBoardCommands } from './service-board-commands';
import type { BoardIntent, IntentOutcome } from './store/board-intents';
import { SAVED } from './store/board-store';

/** O quadro dos testes dos comandos do serviço: três colunas, a do meio oculta, e a de conclusão escolhida. */
export const SERVICE_TEST_BOARD: Board = createBoard({
  lanes: [
    {
      id: 'todo',
      title: 'A fazer',
      cards: [
        {
          id: 'a',
          title: 'A',
          labelIds: ['l-1'],
          checklist: [{ id: 'i-1', text: 'Fazer', done: false }],
        },
        { id: 'b', title: 'B' },
      ],
    },
    { id: 'doing', title: 'Em andamento', cards: [], hidden: true },
    { id: 'done', title: 'Concluído', cards: [] },
  ],
  config: {
    keyPrefix: 'QD',
    doneLaneId: 'done',
    rules: { doneWaitsBlockers: true },
  },
});

export interface FakeStoreParams {
  /** Como cada intenção termina; sem ele, aceita com o id `novo`. */
  readonly outcome?: (intent: BoardIntent) => IntentOutcome;
  readonly current?: Board;
  /** O quadro da tela; sem ele, o quadro de três colunas. */
  readonly shown?: Board;
}

export interface ServiceCommandsSetup {
  /** As intenções mandadas ao armazenamento, na ordem. */
  readonly sent: readonly BoardIntent[];
  readonly refuse: ReturnType<typeof vi.fn>;
  readonly setArchiveLaneHidden: ReturnType<typeof vi.fn>;
  readonly rereadCard: ReturnType<typeof vi.fn>;
  readonly commands: BoardCommands;
}

/** Os comandos do serviço sobre um armazenamento falso, que aceita cada intenção com o id `novo`, salvo pedido. */
export function setupServiceCommands(
  params: FakeStoreParams = {},
): ServiceCommandsSetup {
  const sent: BoardIntent[] = [];
  const refuse = vi.fn();
  const setArchiveLaneHidden = vi.fn();
  const store = {
    send: (intent: BoardIntent) => {
      sent.push(intent);
      const outcome = params.outcome?.(intent) ?? {
        kind: 'done' as const,
        createdId: 'novo',
      };
      return Promise.resolve(outcome);
    },
    snapshot: () => ({
      board: params.current ?? SERVICE_TEST_BOARD,
      status: SAVED,
    }),
  };
  const rereadCard = vi.fn(() => Promise.resolve());
  const commands = serviceBoardCommands({
    store,
    board: params.shown ?? SERVICE_TEST_BOARD,
    refuse,
    setArchiveLaneHidden,
    rereadCard,
  });
  return { sent, refuse, setArchiveLaneHidden, rereadCard, commands };
}

export const REFUSED: IntentOutcome = {
  kind: 'refused',
  message: 'Sem permissão.',
};
