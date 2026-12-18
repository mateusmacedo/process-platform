import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { failed, succeeded } from '@/shared/api/api-result';
import {
  type FakeAutomationApi,
  fakeAutomation,
  fakeAutomationApi,
} from '@/shared/api/automation-api-fake';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';

import { AutomationTestDialog } from './automation-test-dialog';
import { fakeBoardDetails, TEST_BOARD_ID } from './automations-test-kit';

const WORKSPACE = 'w-1';

function renderTest(
  automations: FakeAutomationApi,
  automation = fakeAutomation(),
) {
  const onClose = vi.fn();
  const api = { automations } as unknown as PanelApi;
  render(
    <PanelApiProvider value={api}>
      <AutomationTestDialog
        automation={automation}
        board={fakeBoardDetails()}
        boardId={TEST_BOARD_ID}
        onClose={onClose}
        workspaceId={WORKSPACE}
      />
    </PanelApiProvider>,
  );
  return { onClose };
}

function runTest() {
  fireEvent.click(
    within(screen.getByRole('dialog')).getByRole('button', {
      name: 'Testar a seco',
    }),
  );
}

describe('AutomationTestDialog', () => {
  it('mostra que a automação rodaria e o plano, sem gravar nada', async () => {
    renderTest(fakeAutomationApi([fakeAutomation()]));

    runTest();

    expect(
      await screen.findByText('A automação rodaria com este evento.'),
    ).toBeTruthy();
    expect(screen.getByText('Mover cartão')).toBeTruthy();
    expect(screen.getByText('Nada foi gravado no quadro.')).toBeTruthy();
  });

  it('mostra o motivo quando a automação está desligada e não roda', async () => {
    renderTest(
      fakeAutomationApi([fakeAutomation({ enabled: false })]),
      fakeAutomation({ enabled: false }),
    );

    runTest();

    expect(
      await screen.findByText('A automação não rodaria com este evento.'),
    ).toBeTruthy();
    expect(screen.getByText('A automação está desligada.')).toBeTruthy();
  });

  it('manda o cartão de exemplo com a coluna escolhida e o pai marcado', async () => {
    const base = fakeAutomationApi([fakeAutomation()]);
    const testAutomation = vi.fn(base.testAutomation);
    renderTest({ ...base, testAutomation });
    const dialog = screen.getByRole('dialog');
    fireEvent.change(
      within(dialog).getByLabelText('Coluna do cartão de exemplo'),
      { target: { value: 'col-2' } },
    );
    fireEvent.click(
      within(dialog).getByLabelText('O cartão de exemplo tem cartão pai'),
    );

    runTest();

    await waitFor(() => expect(testAutomation).toHaveBeenCalledTimes(1));
    expect(testAutomation.mock.calls[0]?.[0]).toMatchObject({
      automationId: 'aut-1',
      test: {
        type: 'card.moved',
        version: 1,
        card: { column: 'col-2', parent: 'cartao-pai-de-exemplo' },
      },
    });
  });

  it('manda o cartão sem pai quando a caixa não está marcada', async () => {
    const base = fakeAutomationApi([fakeAutomation()]);
    const testAutomation = vi.fn(base.testAutomation);
    renderTest({ ...base, testAutomation });

    runTest();

    await waitFor(() => expect(testAutomation).toHaveBeenCalledTimes(1));
    expect(testAutomation.mock.calls[0]?.[0]?.test.card.parent).toBe('');
  });

  it('mostra a falha do teste no próprio diálogo', async () => {
    const base = fakeAutomationApi([fakeAutomation()]);
    renderTest({
      ...base,
      testAutomation: async () => failed({ kind: 'server', status: 500 }),
    });

    runTest();

    expect((await screen.findByRole('alert')).textContent).toMatch(
      /O servidor encontrou um problema/,
    );
  });

  it('mostra um tipo de ação que a tela não conhece pelo próprio nome', async () => {
    const base = fakeAutomationApi([fakeAutomation()]);
    renderTest({
      ...base,
      testAutomation: async () =>
        succeeded({
          wouldRun: true,
          reason: null,
          plan: [{ index: 0, kind: 'nova_acao' }],
        }),
    });

    runTest();

    expect(await screen.findByText('nova_acao')).toBeTruthy();
  });
});
