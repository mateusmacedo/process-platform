import {
  act,
  fireEvent,
  render,
  screen,
  waitFor,
} from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { failed, succeeded } from '@/shared/api/api-result';
import { AnalysisStep } from './analysis-step';
import {
  analysisFixture,
  batchFixture,
  createMigrationApiFake,
  PLAN_FIXTURE,
} from './analysis-step-api-fake';
import type { CardTitleReader, CardTitleRequest } from './use-card-titles';
import type { NodeOption } from './version-nodes';

const MIGRATABLE_ENTRY = {
  runId: 'run-1',
  verdict: 'migratable',
  reasons: [],
  cardId: null,
  stepRef: null,
} as const;

const BLOCKED_ENTRY = {
  runId: 'run-2',
  verdict: 'not_migratable',
  reasons: ['incident_open'],
  cardId: null,
  stepRef: null,
} as const;

const WAITING_ENTRY = { ...MIGRATABLE_ENTRY, stepRef: 'review' } as const;
const CARD_ENTRY = { ...MIGRATABLE_ENTRY, cardId: 'card-1' } as const;

const FAILING_CARD_READER: CardTitleReader = async () =>
  failed({ kind: 'unexpected' });

function renderStep(
  api: ReturnType<typeof createMigrationApiFake>,
  stepNodes: readonly NodeOption[] = [],
  readCard: CardTitleReader = FAILING_CARD_READER,
) {
  return render(
    <AnalysisStep
      workspaceId="ws-1"
      plan={PLAN_FIXTURE}
      api={api}
      stepNodes={stepNodes}
      readCard={readCard}
    />,
  );
}

describe('AnalysisStep', () => {
  it('pede a análise ao clicar e mostra o relatório quando ela termina', async () => {
    const requestAnalysis = vi.fn(async () =>
      succeeded(analysisFixture([MIGRATABLE_ENTRY, BLOCKED_ENTRY])),
    );
    renderStep(createMigrationApiFake({ requestAnalysis }));

    fireEvent.click(
      screen.getByRole('button', { name: 'Analisar execuções em curso' }),
    );

    expect(
      await screen.findByText('0 de 75 execuções selecionadas'),
    ).toBeTruthy();
    expect(
      screen.getByText('Há um incidente aberto na execução.'),
    ).toBeTruthy();
    expect(requestAnalysis).toHaveBeenCalledOnce();
  });

  it('mostra o nome da etapa em espera, lido do desenho da versão de origem', async () => {
    const requestAnalysis = vi.fn(async () =>
      succeeded(analysisFixture([WAITING_ENTRY])),
    );
    renderStep(createMigrationApiFake({ requestAnalysis }), [
      { id: 'review', name: 'Analisar pedido' },
    ]);

    fireEvent.click(
      screen.getByRole('button', { name: 'Analisar execuções em curso' }),
    );

    expect(await screen.findByText('Analisar pedido')).toBeTruthy();
    expect(screen.queryByText('review')).toBeNull();
  });

  it('mostra o id da etapa quando o desenho da origem não a traz', async () => {
    const requestAnalysis = vi.fn(async () =>
      succeeded(analysisFixture([WAITING_ENTRY])),
    );
    renderStep(createMigrationApiFake({ requestAnalysis }));

    fireEvent.click(
      screen.getByRole('button', { name: 'Analisar execuções em curso' }),
    );

    expect(await screen.findByText('review')).toBeTruthy();
  });

  it('mostra o código e o título do cartão lidos do board', async () => {
    const requestAnalysis = vi.fn(async () =>
      succeeded(analysisFixture([CARD_ENTRY])),
    );
    const readCard = vi.fn(async () =>
      succeeded({ code: 'QD-1', title: 'Pedido de compra' }),
    );
    renderStep(createMigrationApiFake({ requestAnalysis }), [], readCard);

    fireEvent.click(
      screen.getByRole('button', { name: 'Analisar execuções em curso' }),
    );

    expect(await screen.findByText('QD-1 · Pedido de compra')).toBeTruthy();
    expect(readCard).toHaveBeenCalledWith({
      workspaceId: 'ws-1',
      cardId: 'card-1',
    });
  });

  it('mostra o id do cartão quando a leitura do título falha', async () => {
    const requestAnalysis = vi.fn(async () =>
      succeeded(analysisFixture([CARD_ENTRY])),
    );
    renderStep(createMigrationApiFake({ requestAnalysis }));

    fireEvent.click(
      screen.getByRole('button', { name: 'Analisar execuções em curso' }),
    );

    expect(await screen.findByText('card-1')).toBeTruthy();
  });

  it('mostra 25 execuções por página e lê os títulos só da página mostrada', async () => {
    const entries = Array.from({ length: 30 }, (_, index) => ({
      ...MIGRATABLE_ENTRY,
      runId: `run-${index}`,
      cardId: `card-${index}`,
    }));
    const requestAnalysis = vi.fn(async () =>
      succeeded(analysisFixture(entries)),
    );
    const readCard = vi.fn(async (request: CardTitleRequest) =>
      succeeded({ code: request.cardId.toUpperCase(), title: 'Pedido' }),
    );
    renderStep(createMigrationApiFake({ requestAnalysis }), [], readCard);

    fireEvent.click(
      screen.getByRole('button', { name: 'Analisar execuções em curso' }),
    );

    expect(await screen.findByText('Página 1 de 2')).toBeTruthy();
    await waitFor(() => expect(readCard).toHaveBeenCalledTimes(25));
    expect(screen.queryByText('CARD-29 · Pedido')).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: 'Próxima' }));

    expect(await screen.findByText('Página 2 de 2')).toBeTruthy();
    expect(await screen.findByText('CARD-29 · Pedido')).toBeTruthy();
    expect(readCard).toHaveBeenCalledTimes(30);
  });

  it('mostra o motivo da falha quando a análise termina como FAILED', async () => {
    const failedAnalysis = {
      ...analysisFixture([], 'FAILED'),
      note: 'O run não conseguiu ler as execuções.',
    };
    const requestAnalysis = vi.fn(async () => succeeded(failedAnalysis));
    renderStep(createMigrationApiFake({ requestAnalysis }));

    fireEvent.click(
      screen.getByRole('button', { name: 'Analisar execuções em curso' }),
    );

    expect(
      await screen.findByText('O run não conseguiu ler as execuções.'),
    ).toBeTruthy();
    expect(
      screen.getByRole('button', { name: 'Analisar de novo' }),
    ).toBeTruthy();
  });

  it('mostra o aviso de corte acima do relatório quando a análise traz nota', async () => {
    const cutAnalysis = {
      ...analysisFixture([MIGRATABLE_ENTRY]),
      note: 'Lote cortado em 500 execuções.',
    };
    const requestAnalysis = vi.fn(async () => succeeded(cutAnalysis));
    renderStep(createMigrationApiFake({ requestAnalysis }));

    fireEvent.click(
      screen.getByRole('button', { name: 'Analisar execuções em curso' }),
    );

    expect(
      await screen.findByText('Lote cortado em 500 execuções.'),
    ).toBeTruthy();
    expect(screen.getByText('0 de 75 execuções selecionadas')).toBeTruthy();
  });

  it('mostra o vazio quando a versão não tem execução em curso', async () => {
    const requestAnalysis = vi.fn(async () => succeeded(analysisFixture([])));
    renderStep(createMigrationApiFake({ requestAnalysis }));

    fireEvent.click(
      screen.getByRole('button', { name: 'Analisar execuções em curso' }),
    );

    expect(
      await screen.findByText('Nenhuma execução em curso nesta versão.'),
    ).toBeTruthy();
  });

  it('oferece "Tentar de novo" quando a análise falha e repete com a mesma chave', async () => {
    const requestAnalysis = vi
      .fn()
      .mockResolvedValueOnce(failed({ kind: 'network' }))
      .mockResolvedValueOnce(succeeded(analysisFixture([MIGRATABLE_ENTRY])));
    renderStep(createMigrationApiFake({ requestAnalysis }));

    fireEvent.click(
      screen.getByRole('button', { name: 'Analisar execuções em curso' }),
    );
    fireEvent.click(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    );

    expect(
      await screen.findByText('0 de 75 execuções selecionadas'),
    ).toBeTruthy();
    const keys = requestAnalysis.mock.calls.map(
      (call) => (call[0] as { idempotencyKey: string }).idempotencyKey,
    );
    expect(keys[0]).toBe(keys[1]);
  });

  it('não oferece nova tentativa quando o acesso é negado', async () => {
    const requestAnalysis = vi.fn(async () =>
      failed({ kind: 'unexpected', status: 403 }),
    );
    renderStep(createMigrationApiFake({ requestAnalysis }));

    fireEvent.click(
      screen.getByRole('button', { name: 'Analisar execuções em curso' }),
    );

    expect(
      await screen.findByText(
        'Você não tem permissão para migrar as execuções deste processo.',
      ),
    ).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Tentar de novo' })).toBeNull();
  });

  it('espera a análise em curso até ela terminar', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      const viewAnalysis = vi
        .fn()
        .mockResolvedValue(succeeded(analysisFixture([MIGRATABLE_ENTRY])));
      renderStep(
        createMigrationApiFake({
          requestAnalysis: async () =>
            succeeded(analysisFixture([], 'RUNNING')),
          viewAnalysis,
        }),
      );

      fireEvent.click(
        screen.getByRole('button', { name: 'Analisar execuções em curso' }),
      );
      expect(
        await screen.findByText('Analisando as execuções em curso…'),
      ).toBeTruthy();

      await act(async () => {
        await vi.advanceTimersByTimeAsync(2000);
      });
      expect(
        await screen.findByText('0 de 75 execuções selecionadas'),
      ).toBeTruthy();
      expect(viewAnalysis).toHaveBeenCalledOnce();
    } finally {
      vi.useRealTimers();
    }
  });

  it('marca o relatório como vencido quando o lote recusa a análise antiga', async () => {
    const startBatch = vi.fn(async () =>
      failed({
        kind: 'unexpected',
        status: 409,
        problem: {
          type: 'migration_analysis_stale',
          title: 'vencida',
          status: 409,
        },
      }),
    );
    renderStep(
      createMigrationApiFake({
        requestAnalysis: async () =>
          succeeded(analysisFixture([MIGRATABLE_ENTRY])),
        startBatch,
      }),
    );
    fireEvent.click(
      screen.getByRole('button', { name: 'Analisar execuções em curso' }),
    );
    fireEvent.click(
      await screen.findByLabelText('Selecionar a execução run-1'),
    );
    fireEvent.click(
      screen.getByRole('button', { name: 'Continuar com 1 execução' }),
    );
    fireEvent.click(screen.getByLabelText(/Entendo/));
    fireEvent.click(screen.getByRole('button', { name: 'Migrar 1 execução' }));

    expect(
      await screen.findByRole('button', { name: 'Reanalisar' }),
    ).toBeTruthy();
    expect(screen.getByText(/A análise ficou vencida/)).toBeTruthy();
  });

  it('sai do relatório para o acompanhamento depois de confirmar o lote', async () => {
    const startBatch = vi.fn(async () =>
      succeeded(
        batchFixture({
          items: [
            { runId: 'run-1', status: 'DONE', reason: null, newRunId: null },
          ],
          report: {
            done: 1,
            failed: 0,
            cancelled: 0,
            pending: 0,
            inProgress: 0,
          },
        }),
      ),
    );
    renderStep(
      createMigrationApiFake({
        requestAnalysis: async () =>
          succeeded(analysisFixture([MIGRATABLE_ENTRY])),
        startBatch,
      }),
    );
    fireEvent.click(
      screen.getByRole('button', { name: 'Analisar execuções em curso' }),
    );
    fireEvent.click(
      await screen.findByLabelText('Selecionar a execução run-1'),
    );
    fireEvent.click(
      screen.getByRole('button', { name: 'Continuar com 1 execução' }),
    );
    fireEvent.click(screen.getByLabelText(/Entendo/));
    fireEvent.click(screen.getByRole('button', { name: 'Migrar 1 execução' }));

    expect(await screen.findByText(/Relatório final/)).toBeTruthy();
    expect(startBatch).toHaveBeenCalledOnce();
  });
});
