import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import {
  type FakeAutomationApi,
  fakeAutomation,
  fakeAutomationApi,
} from '@/shared/api/automation-api-fake';
import type { AutomationExecutionData } from '@/shared/api/automation-execution-contract';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';

import { AutomationHistoryDialog } from './automation-history-dialog';

const RAN: AutomationExecutionData = {
  eventId: 'evt-1',
  eventType: 'card.moved',
  depth: 1,
  at: '2026-12-17T12:00:00.000Z',
  status: 'RAN',
  reason: null,
  detail: null,
  actions: [
    { position: 0, kind: 'move_card', outcome: 'APPLIED', reason: null },
    {
      position: 1,
      kind: 'assign_card',
      outcome: 'IGNORED',
      reason: 'O cartão já está assim.',
    },
  ],
};

const CHAIN_CUT: AutomationExecutionData = {
  eventId: 'evt-2',
  eventType: 'run.closed',
  depth: 5,
  at: '2026-12-17T12:05:00.000Z',
  status: 'SKIPPED',
  reason: 'automation_chain_limit',
  detail: null,
  actions: [],
};

/** Quatro execuções para encher uma página, e a quinta na página seguinte. */
function page(prefix: string, count: number): AutomationExecutionData[] {
  return Array.from({ length: count }, (_, index) => ({
    ...RAN,
    eventId: `${prefix}-${index}`,
    actions: [],
  }));
}

interface RenderOptions {
  readonly automations: FakeAutomationApi;
  readonly onClose?: () => void;
}

function renderHistory({ automations, onClose = vi.fn() }: RenderOptions) {
  const api = { automations } as unknown as PanelApi;
  render(
    <PanelApiProvider value={api}>
      <AutomationHistoryDialog
        automation={fakeAutomation({ name: 'Mover ao concluir' })}
        boardId="b-1"
        onClose={onClose}
        workspaceId="w-1"
      />
    </PanelApiProvider>,
  );
  return onClose;
}

describe('AutomationHistoryDialog', () => {
  it('mostra que o histórico está carregando enquanto a primeira página não chega', () => {
    renderHistory({ automations: fakeAutomationApi([fakeAutomation()]) });

    expect(screen.getByText('Carregando o histórico…')).toBeTruthy();
  });

  it('diz que a automação ainda não rodou quando o histórico está vazio', async () => {
    renderHistory({ automations: fakeAutomationApi([fakeAutomation()]) });

    expect(
      await screen.findByText('Esta automação ainda não rodou.'),
    ).toBeTruthy();
  });

  it('mostra cada execução com a situação, o motivo e o resultado de cada ação', async () => {
    renderHistory({
      automations: fakeAutomationApi([fakeAutomation()], {
        executionPages: [[RAN, CHAIN_CUT]],
      }),
    });

    expect(await screen.findByText(/Situação: Rodou/)).toBeTruthy();
    expect(screen.getByText('Mover cartão: Aplicada')).toBeTruthy();
    expect(
      screen.getByText('Atribuir cartão: Ignorada (O cartão já está assim.)'),
    ).toBeTruthy();
    expect(screen.getByText(/Situação: Não rodou/)).toBeTruthy();
    expect(screen.getByText(/limite de encadeamento/)).toBeTruthy();
    expect(screen.getByText(/Processo encerrado/)).toBeTruthy();
  });

  it('carrega a página seguinte pelo botão e some com ele na última página', async () => {
    renderHistory({
      automations: fakeAutomationApi([fakeAutomation()], {
        executionPages: [page('primeira', 5), [CHAIN_CUT]],
      }),
    });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Carregar mais' }),
    );

    await waitFor(() => {
      expect(screen.getByText(/Não rodou/)).toBeTruthy();
    });
    expect(screen.queryByRole('button', { name: 'Carregar mais' })).toBeNull();
  });

  it('mostra o erro com "Tentar de novo" e carrega quando a tentativa passa', async () => {
    let failing = true;
    const automations = fakeAutomationApi([fakeAutomation()], {
      executionPages: [[RAN]],
      refuse: (operation) =>
        failing && operation === 'listExecutions'
          ? { kind: 'server', status: 500 }
          : null,
    });
    renderHistory({ automations });

    expect(await screen.findByRole('alert')).toBeTruthy();
    failing = false;
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(await screen.findByText(/Situação: Rodou/)).toBeTruthy();
  });

  it('mantém as execuções já lidas quando a página seguinte falha', async () => {
    let failing = false;
    const automations = fakeAutomationApi([fakeAutomation()], {
      executionPages: [[RAN], [CHAIN_CUT]],
      refuse: (operation) =>
        failing && operation === 'listExecutions'
          ? { kind: 'server', status: 500 }
          : null,
    });
    renderHistory({ automations });
    await screen.findByText(/Situação: Rodou/);

    failing = true;
    fireEvent.click(screen.getByRole('button', { name: 'Carregar mais' }));

    expect(await screen.findByRole('alert')).toBeTruthy();
    expect(screen.getByText(/Situação: Rodou/)).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Carregar mais' })).toBeTruthy();
  });

  it('fecha pelo botão Fechar', async () => {
    const onClose = renderHistory({
      automations: fakeAutomationApi([fakeAutomation()]),
    });

    fireEvent.click(await screen.findByRole('button', { name: 'Fechar' }));

    expect(onClose).toHaveBeenCalledTimes(1);
  });
});
