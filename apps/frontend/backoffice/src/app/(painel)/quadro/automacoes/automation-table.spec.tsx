import { fireEvent, render, screen, within } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { fakeAutomation } from '@/shared/api/automation-api-fake';

import { AutomationTable, triggerLabel } from './automation-table';

function handlers() {
  return {
    onEdit: vi.fn(),
    onTest: vi.fn(),
    onHistory: vi.fn(),
    onToggle: vi.fn(),
    onRemove: vi.fn(),
  };
}

describe('triggerLabel', () => {
  it('traduz o evento que a tela conhece', () => {
    expect(triggerLabel(fakeAutomation())).toBe('Cartão movido');
  });

  it('mostra o tipo do evento que a tela não conhece, sem traduzir', () => {
    const automation = fakeAutomation({
      trigger: {
        kind: 'event',
        type: 'card.restored',
        version: 1,
        intervalSeconds: null,
        sourceColumnId: null,
      },
    });

    expect(triggerLabel(automation)).toBe('card.restored');
  });

  it('mostra um texto próprio quando o gatilho não tem evento', () => {
    const automation = fakeAutomation({
      trigger: {
        kind: 'schedule',
        type: null,
        version: null,
        intervalSeconds: 60,
        sourceColumnId: 'c-todo',
      },
    });

    expect(triggerLabel(automation)).toBe('Agenda a cada 1 minutos');
  });

  it('mostra que o gatilho de evento não tem tipo', () => {
    const automation = fakeAutomation({
      trigger: {
        kind: 'event',
        type: null,
        version: null,
        intervalSeconds: null,
        sourceColumnId: null,
      },
    });

    expect(triggerLabel(automation)).toBe('Gatilho sem evento');
  });

  it('mostra que a agenda não tem intervalo', () => {
    const automation = fakeAutomation({
      trigger: {
        kind: 'schedule',
        type: null,
        version: null,
        intervalSeconds: null,
        sourceColumnId: 'c-todo',
      },
    });

    expect(triggerLabel(automation)).toBe('Agenda sem intervalo');
  });
});

describe('AutomationTable', () => {
  it('mostra nome, gatilho e a situação de cada automação', () => {
    render(
      <AutomationTable
        automations={[
          fakeAutomation({ name: 'Mover' }),
          fakeAutomation({ id: 'aut-2', name: 'Etiquetar', enabled: false }),
        ]}
        busyId={null}
        canEdit
        {...handlers()}
      />,
    );

    expect(screen.getByRole('cell', { name: 'Mover' })).toBeTruthy();
    expect(screen.getByText('Ligada')).toBeTruthy();
    expect(screen.getByText('Desligada')).toBeTruthy();
  });

  it('com a edição, cada linha tem ligar ou desligar, editar, testar e excluir', () => {
    const actions = handlers();
    render(
      <AutomationTable
        automations={[fakeAutomation()]}
        busyId={null}
        canEdit
        {...actions}
      />,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Desligar' }));
    fireEvent.click(screen.getByRole('button', { name: 'Editar' }));
    fireEvent.click(screen.getByRole('button', { name: 'Testar' }));
    fireEvent.click(screen.getByRole('button', { name: 'Excluir' }));

    expect(actions.onToggle).toHaveBeenCalledTimes(1);
    expect(actions.onEdit).toHaveBeenCalledTimes(1);
    expect(actions.onTest).toHaveBeenCalledTimes(1);
    expect(actions.onRemove).toHaveBeenCalledTimes(1);
  });

  it('oferece Ligar para uma automação desligada', () => {
    render(
      <AutomationTable
        automations={[fakeAutomation({ enabled: false })]}
        busyId={null}
        canEdit
        {...handlers()}
      />,
    );

    expect(screen.getByRole('button', { name: 'Ligar' })).toBeTruthy();
  });

  it('sem a edição, a lista só mostra o que a pessoa lê', () => {
    render(
      <AutomationTable
        automations={[fakeAutomation()]}
        busyId={null}
        canEdit={false}
        {...handlers()}
      />,
    );

    expect(screen.queryByRole('button', { name: 'Editar' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Excluir' })).toBeNull();
    expect(screen.queryByRole('columnheader', { name: 'Ações' })).toBeNull();
  });

  it('sem a edição, o histórico continua disponível para quem lê', () => {
    const actions = handlers();
    render(
      <AutomationTable
        automations={[fakeAutomation({ name: 'Mover' })]}
        busyId={null}
        canEdit={false}
        {...actions}
      />,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Histórico de Mover' }));

    expect(actions.onHistory).toHaveBeenCalledTimes(1);
  });

  it('desabilita os botões da linha que está ocupada', () => {
    const automation = fakeAutomation();
    render(
      <AutomationTable
        automations={[automation]}
        busyId={automation.id}
        canEdit
        {...handlers()}
      />,
    );

    const row = screen.getByRole('row', { name: /Mover ao concluir/ });
    expect(
      (
        within(row).getByRole('button', {
          name: 'Desligar',
        }) as HTMLButtonElement
      ).disabled,
    ).toBe(true);
  });
});
