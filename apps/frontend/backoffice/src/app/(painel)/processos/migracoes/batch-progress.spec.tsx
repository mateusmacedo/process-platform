import { act, fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { failed, succeeded } from '@/shared/api/api-result';
import { batchFixture, createMigrationApiFake } from './analysis-step-api-fake';
import { BatchProgress } from './batch-progress';

const IN_FLIGHT = batchFixture({
  items: [
    { runId: 'run-1', status: 'IN_PROGRESS', reason: null, newRunId: null },
    { runId: 'run-2', status: 'PENDING', reason: null, newRunId: null },
  ],
  report: { done: 0, failed: 0, cancelled: 0, pending: 1, inProgress: 1 },
});

const FINISHED = batchFixture({
  items: [
    { runId: 'run-1', status: 'DONE', reason: null, newRunId: null },
    {
      runId: 'run-2',
      status: 'FAILED',
      reason: 'data_invalid',
      newRunId: null,
    },
  ],
  report: { done: 1, failed: 1, cancelled: 0, pending: 0, inProgress: 0 },
});

describe('BatchProgress', () => {
  it('mostra a situação de cada item e o motivo da falha em PT-BR', () => {
    render(
      <BatchProgress
        workspaceId="ws-1"
        api={createMigrationApiFake()}
        initial={FINISHED}
      />,
    );

    expect(screen.getByText('Migrada')).toBeTruthy();
    expect(screen.getByText('Falhou')).toBeTruthy();
    expect(
      screen.getByText('Os dados levados não validam na versão de destino.'),
    ).toBeTruthy();
    expect(screen.getByText(/Relatório final/)).toBeTruthy();
  });

  it('cancela os que não começaram e atualiza o lote', async () => {
    const cancelBatch = vi.fn(async () =>
      succeeded(
        batchFixture({
          items: [
            {
              runId: 'run-2',
              status: 'CANCELLED',
              reason: null,
              newRunId: null,
            },
          ],
          report: {
            done: 0,
            failed: 0,
            cancelled: 1,
            pending: 0,
            inProgress: 0,
          },
        }),
      ),
    );
    render(
      <BatchProgress
        workspaceId="ws-1"
        api={createMigrationApiFake({ cancelBatch })}
        initial={IN_FLIGHT}
      />,
    );

    fireEvent.click(
      screen.getByRole('button', { name: 'Cancelar os que não começaram' }),
    );

    expect(await screen.findByText('Cancelada')).toBeTruthy();
    expect(cancelBatch).toHaveBeenCalledOnce();
  });

  it('espera o lote em curso e mostra o erro com "Tentar de novo"', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      const viewBatch = vi.fn(async () => failed({ kind: 'network' }));
      render(
        <BatchProgress
          workspaceId="ws-1"
          api={createMigrationApiFake({ viewBatch })}
          initial={IN_FLIGHT}
        />,
      );

      await act(async () => {
        await vi.advanceTimersByTimeAsync(2000);
      });

      expect(
        await screen.findByRole('button', { name: 'Tentar de novo' }),
      ).toBeTruthy();
      expect(viewBatch).toHaveBeenCalledOnce();
    } finally {
      vi.useRealTimers();
    }
  });
});
