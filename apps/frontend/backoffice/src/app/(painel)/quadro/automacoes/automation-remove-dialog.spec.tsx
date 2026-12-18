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
import { ToastProvider } from '@/shared/ui/toast';

import { AutomationRemoveDialog } from './automation-remove-dialog';
import { TEST_BOARD_ID } from './automations-test-kit';

function renderRemove(automations: FakeAutomationApi) {
  const onClose = vi.fn();
  const onRemoved = vi.fn();
  const api = { automations } as unknown as PanelApi;
  render(
    <PanelApiProvider value={api}>
      <ToastProvider>
        <AutomationRemoveDialog
          automation={fakeAutomation()}
          boardId={TEST_BOARD_ID}
          onClose={onClose}
          onRemoved={onRemoved}
          workspaceId="w-1"
        />
      </ToastProvider>
    </PanelApiProvider>,
  );
  return { onClose, onRemoved, automations };
}

function confirmRemoval() {
  fireEvent.click(
    within(screen.getByRole('dialog')).getByRole('button', {
      name: 'Excluir automação',
    }),
  );
}

describe('AutomationRemoveDialog', () => {
  it('exclui com a revisão lida agora e fecha a janela', async () => {
    const automations = fakeAutomationApi([fakeAutomation()]);
    const { onClose, onRemoved } = renderRemove(automations);

    confirmRemoval();

    await waitFor(() => expect(onRemoved).toHaveBeenCalledTimes(1));
    expect(onClose).toHaveBeenCalledTimes(1);
    expect(automations.automations()).toHaveLength(0);
  });

  it('mostra a falha da leitura da revisão e não exclui', async () => {
    const base = fakeAutomationApi([fakeAutomation()]);
    const removeAutomation = vi.fn(base.removeAutomation);
    const { onRemoved } = renderRemove({
      ...base,
      getAutomation: async () => failed({ kind: 'server', status: 500 }),
      removeAutomation,
    });

    confirmRemoval();

    expect((await screen.findByRole('alert')).textContent).toMatch(
      /O servidor encontrou um problema/,
    );
    expect(removeAutomation).not.toHaveBeenCalled();
    expect(onRemoved).not.toHaveBeenCalled();
  });

  it('avisa quando o quadro não informa a revisão antes de excluir', async () => {
    const base = fakeAutomationApi([fakeAutomation()]);
    const removeAutomation = vi.fn(base.removeAutomation);
    renderRemove({
      ...base,
      getAutomation: async () =>
        succeeded({ automation: fakeAutomation(), revision: null }),
      removeAutomation,
    });

    confirmRemoval();

    expect((await screen.findByRole('alert')).textContent).toMatch(
      'O quadro não informou a versão da automação',
    );
    expect(removeAutomation).not.toHaveBeenCalled();
  });

  it('mostra a falha da exclusão quando a revisão mudou depois da leitura', async () => {
    const base = fakeAutomationApi([fakeAutomation()]);
    renderRemove({
      ...base,
      removeAutomation: async () =>
        failed({
          kind: 'conflict',
          status: 412,
          problem: { type: 'precondition_failed', title: 'p', status: 412 },
        }),
    });

    confirmRemoval();

    expect((await screen.findByRole('alert')).textContent).toMatch(
      /mudou em outro lugar/,
    );
  });
});
