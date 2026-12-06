import { tokenAt } from '@/shared/process/engine-test-kit';

import type { Board, BoardCard } from './model/board';
import { ALREADY_RUNNING, advanceProcess } from './model/process-run';
import {
  boardProcess,
  cardOf,
  delegatedPair,
  processBoard,
  runningCard,
  runOf,
} from './model/process-test-data';
import { serviceProcessCommands } from './service-process-commands';
import type { BoardIntent, IntentOutcome } from './store/board-intents';
import { SAVED } from './store/board-store';

const process = boardProcess();
const plain: BoardCard = { id: 'a', title: 'Contrato' };

interface SetupParams {
  readonly board: Board;
  readonly outcome?: (intent: BoardIntent) => IntentOutcome;
}

function setup(params: SetupParams) {
  const sent: BoardIntent[] = [];
  const refuse = vi.fn();
  const store = {
    send: (intent: BoardIntent) => {
      sent.push(intent);
      const outcome = params.outcome?.(intent) ?? {
        kind: 'done' as const,
        createdId: 'child-1',
      };
      return Promise.resolve(outcome);
    },
    snapshot: () => ({ board: params.board, status: SAVED }),
  };
  const service = serviceProcessCommands({
    sender: { store, refuse },
    board: params.board,
  });
  return { sent, refuse, ...service };
}

async function settle(): Promise<void> {
  for (let round = 0; round < 5; round += 1) {
    await Promise.resolve();
  }
}

describe('serviceProcessCommands', () => {
  it('inicia o processo gravando os roteiros e a execução do card', async () => {
    const { sent, commands } = setup({
      board: processBoard({ todo: [plain] }),
    });

    await expect(
      commands.startProcess({ cardId: 'a', process }),
    ).resolves.toBeUndefined();

    expect(sent.map((intent) => intent.kind)).toEqual([
      'legacy-bindings',
      'card-process',
    ]);
  });

  it('devolve a recusa do motor sem chamar o serviço', async () => {
    const board = processBoard({
      todo: [runningCard({ id: 'a' })],
      processes: [process],
    });
    const { sent, commands } = setup({ board });

    await expect(commands.startProcess({ cardId: 'a', process })).resolves.toBe(
      ALREADY_RUNNING,
    );
    expect(sent).toEqual([]);
  });

  it('devolve a recusa do serviço ao avançar a etapa', async () => {
    const board = processBoard({
      todo: [runningCard({ id: 'a' })],
      processes: [process],
    });
    const run = runOf(cardOf({ board, cardId: 'a' }));
    const tokenId = tokenAt({ run, stepRef: 'a' }).id;
    const { sent, commands } = setup({
      board,
      outcome: () => ({ kind: 'refused', message: 'Fora do ar.' }),
    });

    await expect(
      commands.advanceProcess({
        cardId: 'a',
        action: { kind: 'complete', tokenId },
        by: 'Ana',
      }),
    ).resolves.toBe('Fora do ar.');
    expect(sent.map((intent) => intent.kind)).toEqual(['card-process']);
  });

  it('não muda nada ao resolver a etapa de um card que não executa etapa de outro', async () => {
    const { sent, commands } = setup({
      board: processBoard({ todo: [plain] }),
    });

    const refusal = await commands.resolveDelegatedStep({
      cardId: 'a',
      action: { kind: 'complete', tokenId: 'sumiu' },
    });

    expect(refusal).toBeDefined();
    expect(sent).toEqual([]);
  });

  it('não tira a execução em andamento, e avisa a recusa do serviço quando tira a encerrada', async () => {
    const board = processBoard({
      todo: [runningCard({ id: 'a' })],
      processes: [process],
    });
    const running = setup({ board });

    running.commands.removeProcess('a');
    await settle();

    expect(running.sent).toEqual([]);
  });

  it('cria o card filho da etapa no serviço e grava as duas pontas com o id que ele deu', async () => {
    const board = processBoard({
      todo: [runningCard({ id: 'a' })],
      processes: [process],
    });
    const run = runOf(cardOf({ board, cardId: 'a' }));
    const tokenId = tokenAt({ run, stepRef: 'a' }).id;
    const { sent, commands } = setup({ board });

    await expect(
      commands.delegateStep({ cardId: 'a', tokenId, by: 'Ana' }),
    ).resolves.toBe('child-1');

    expect(sent[0]).toMatchObject({ kind: 'add-card', parentId: 'a' });
    expect(sent.slice(1).map((intent) => intent.kind)).toEqual(
      expect.arrayContaining(['card-process', 'card-step-of']),
    );
    expect(sent.find((intent) => intent.kind === 'card-step-of')).toMatchObject(
      { cardId: 'child-1', stepOf: { cardId: 'a', tokenId } },
    );
  });

  it('avisa e não cria o card filho quando o motor recusa delegar', async () => {
    const { sent, refuse, commands } = setup({
      board: processBoard({ todo: [plain] }),
    });

    await expect(
      commands.delegateStep({ cardId: 'a', tokenId: 'sumiu' }),
    ).resolves.toBeUndefined();

    expect(refuse).toHaveBeenCalled();
    expect(sent).toEqual([]);
  });

  it('não grava as pontas quando o serviço recusa criar o card filho', async () => {
    const board = processBoard({
      todo: [runningCard({ id: 'a' })],
      processes: [process],
    });
    const run = runOf(cardOf({ board, cardId: 'a' }));
    const tokenId = tokenAt({ run, stepRef: 'a' }).id;
    const { sent, refuse, commands } = setup({
      board,
      outcome: () => ({ kind: 'refused', message: 'Coluna cheia.' }),
    });

    await expect(
      commands.delegateStep({ cardId: 'a', tokenId }),
    ).resolves.toBeUndefined();

    expect(sent.map((intent) => intent.kind)).toEqual(['add-card']);
    expect(refuse).toHaveBeenCalledWith('Coluna cheia.');
  });

  it('não pede nada depois de uma mudança que não provoca reação do motor', async () => {
    const board = processBoard({ todo: [plain] });
    const { sent, react } = setup({ board });

    react({ before: board, after: board });
    await settle();

    expect(sent).toEqual([]);
  });

  it('leva ao serviço a etapa que o card filho concluiu ao chegar à conclusão, e avisa a recusa', async () => {
    const { owner, child } = delegatedPair({
      ownerId: 'o',
      childId: 'c',
      stepRef: 'a',
    });
    const before = processBoard({ todo: [owner, child], processes: [process] });
    const after = processBoard({
      todo: [owner],
      done: [child],
      processes: [process],
    });
    const { sent, refuse, react } = setup({
      board: before,
      outcome: () => ({ kind: 'refused', message: 'Fora do ar.' }),
    });

    react({ before, after });
    await settle();

    expect(sent[0]).toMatchObject({ kind: 'card-process', cardId: 'o' });
    expect(refuse).toHaveBeenCalledWith('Fora do ar.');
  });

  it('avisa quando o serviço recusa gravar as pontas do card filho já criado', async () => {
    const board = processBoard({
      todo: [runningCard({ id: 'a' })],
      processes: [process],
    });
    const run = runOf(cardOf({ board, cardId: 'a' }));
    const tokenId = tokenAt({ run, stepRef: 'a' }).id;
    const { refuse, commands } = setup({
      board,
      outcome: (intent) =>
        intent.kind === 'add-card'
          ? { kind: 'done', createdId: 'child-1' }
          : { kind: 'refused', message: 'Campo grande demais.' },
    });

    await expect(commands.delegateStep({ cardId: 'a', tokenId })).resolves.toBe(
      'child-1',
    );

    expect(refuse).toHaveBeenCalledWith('Campo grande demais.');
  });

  it('tira do card a execução cancelada e avisa a recusa do serviço', async () => {
    const running = processBoard({
      todo: [runningCard({ id: 'a' })],
      processes: [process],
    });
    const cancelled = advanceProcess({
      board: running,
      cardId: 'a',
      action: { kind: 'cancel' },
      at: '2026-12-06T10:00:00.000Z',
    });
    const board = cancelled.ok ? cancelled.board : running;
    const { sent, refuse, commands } = setup({
      board,
      outcome: () => ({ kind: 'refused', message: 'Fora do ar.' }),
    });

    commands.removeProcess('a');
    await settle();

    expect(sent).toEqual([
      { kind: 'card-process', cardId: 'a', process: null },
    ]);
    expect(refuse).toHaveBeenCalledWith('Fora do ar.');
  });
});
