import { fireEvent, screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import {
  fakeAutomation,
  fakeAutomationApi,
} from '@/shared/api/automation-api-fake';
import type { AutomationExecutionData } from '@/shared/api/automation-execution-contract';

import { renderAutomations } from './automations-test-kit';

const EXECUTION: AutomationExecutionData = {
  eventId: 'evt-1',
  eventType: 'card.moved',
  depth: 1,
  at: '2026-12-17T12:00:00.000Z',
  status: 'RAN',
  reason: null,
  detail: null,
  actions: [
    { position: 0, kind: 'move_card', outcome: 'APPLIED', reason: null },
  ],
};

describe('AutomationsContent: histórico', () => {
  it('abre o histórico da linha escolhida e mostra as execuções dela', async () => {
    renderAutomations({
      automations: fakeAutomationApi([fakeAutomation()], {
        executionPages: [[EXECUTION]],
      }),
    });

    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Histórico de Mover ao concluir',
      }),
    );

    const dialog = screen.getByRole('dialog');
    expect(
      within(dialog).getByText('Histórico de "Mover ao concluir"'),
    ).toBeTruthy();
    expect(
      await within(dialog).findByText('Mover cartão: Aplicada'),
    ).toBeTruthy();
  });
});

describe('AutomationsContent: ligar com a leitura falhando', () => {
  it('mostra o aviso quando a leitura da automação antes de ligar falha', async () => {
    renderAutomations({
      automations: fakeAutomationApi([fakeAutomation()], {
        refuse: (operation) =>
          operation === 'getAutomation'
            ? { kind: 'server', status: 500 }
            : null,
      }),
    });

    fireEvent.click(await screen.findByRole('button', { name: 'Desligar' }));

    expect(await screen.findByRole('alert')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Desligar' })).toBeTruthy();
  });
});

describe('AutomationsContent: estado vazio para quem pode editar', () => {
  it('"Criar do zero" abre o editor de uma automação nova', async () => {
    renderAutomations({ automations: fakeAutomationApi([]) });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Criar do zero' }),
    );

    expect(
      within(screen.getByRole('dialog')).getByText('Nova automação'),
    ).toBeTruthy();
  });

  it('mostra a leitura de automações quando o servidor recusa a lista', async () => {
    renderAutomations({
      automations: fakeAutomationApi([fakeAutomation()], {
        refuse: (operation) =>
          operation === 'listAutomations'
            ? { kind: 'server', status: 500 }
            : null,
      }),
    });

    expect(await screen.findByRole('alert')).toBeTruthy();
  });
});
