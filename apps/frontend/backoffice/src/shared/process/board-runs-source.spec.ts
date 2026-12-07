import {
  type BoardEntry,
  collectRuns,
  type LoadedBoardRuns,
} from './board-runs-source';
import { deliveryRun, testBoard } from './board-runs-test-kit';

/** Meia hora depois do início das execuções de teste: dentro do prazo de "Separar". */
const IN_TIME = '2026-11-26T10:30:00.000Z';
/** Duas horas depois do início: o prazo de "Separar" já passou. */
const LATE = '2026-11-26T12:00:00.000Z';

interface CardParams {
  readonly id: string;
  readonly number: number;
  /** Quando a execução do card começou; sem valor, o início padrão das execuções de teste. */
  readonly startedAt?: string;
}

function runningCard(params: CardParams) {
  const { id, number, startedAt } = params;
  const overrides = startedAt === undefined ? {} : { startedAt };
  return { id, number, title: 'Atender', process: deliveryRun(overrides) };
}

function labels(reading: LoadedBoardRuns): readonly string[] {
  return reading.runs.map((run) => `${run.boardName}: ${run.cardLabel}`);
}

describe('collectRuns', () => {
  const sales: BoardEntry = {
    id: 'board-1',
    name: 'Vendas',
    content: {
      kind: 'read',
      board: testBoard({
        cards: [
          runningCard({
            id: 'card-1',
            number: 1,
            startedAt: '2026-11-26T09:00:00.000Z',
          }),
        ],
      }),
    },
  };
  const support: BoardEntry = {
    id: 'board-2',
    name: 'Suporte',
    content: {
      kind: 'read',
      board: testBoard({
        cards: [
          runningCard({
            id: 'card-1',
            number: 4,
            startedAt: '2026-11-20T09:00:00.000Z',
          }),
        ],
      }),
    },
  };

  it('junta as execuções de todos os quadros lidos, das iniciadas há mais tempo para as mais novas', () => {
    const reading = collectRuns({ entries: [sales, support], at: IN_TIME });

    expect(labels(reading)).toEqual([
      'Suporte: QD-4 Atender',
      'Vendas: QD-1 Atender',
    ]);
    expect(reading.unreadBoards).toEqual([]);
  });

  it('usa o instante da leitura para dizer o que está atrasado', () => {
    const reading = collectRuns({ entries: [sales], at: LATE });

    expect(reading.runs[0]?.overdue).toBe(true);
  });

  it('diz o nome dos quadros que não deu para ler e segue com os outros', () => {
    const broken: BoardEntry = {
      id: 'board-3',
      name: 'Financeiro',
      content: { kind: 'unread' },
    };

    const reading = collectRuns({ entries: [broken, sales], at: IN_TIME });

    expect(labels(reading)).toEqual(['Vendas: QD-1 Atender']);
    expect(reading.unreadBoards).toEqual(['Financeiro']);
  });

  it('não conta como falha o quadro que não tem conteúdo', () => {
    const empty: BoardEntry = {
      id: 'board-4',
      name: 'Novo',
      content: { kind: 'absent' },
    };

    expect(collectRuns({ entries: [empty], at: IN_TIME })).toEqual({
      kind: 'loaded',
      runs: [],
      unreadBoards: [],
    });
  });
});
