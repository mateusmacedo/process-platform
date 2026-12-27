import { fireEvent, screen, within } from '@testing-library/react';

import { readyChoices } from '../activity-choices-test-kit';
import { UNBOUND_ACTIVITY } from '../activity-problems';
import {
  COMMON_ACTIVITY,
  GUIDED_DECLARATIONS,
  HTTP_GUIDED,
  SOAP_GUIDED,
} from '../model/contracts-test-kit';
import { openBlockFields, operationSelect } from './block-operation-test-kit';

const CONNECTION = {
  connectionId: 'con-7f3a',
  name: 'Estoque',
  type: 'http' as const,
};

const base = readyChoices();

const choices = readyChoices({
  activities: [COMMON_ACTIVITY, HTTP_GUIDED, SOAP_GUIDED],
  connections:
    base.connections.kind === 'ready'
      ? [
          { ...base.connections.value[0], ...CONNECTION },
          ...base.connections.value,
        ]
      : [],
});

function open(data = {}) {
  return openBlockFields({
    type: 'automated-task',
    data,
    choices,
    declarations: GUIDED_DECLARATIONS,
  });
}

function activityOptions(): (string | null)[] {
  const select = screen.getByRole('combobox', { name: 'Atividade' });
  return within(select)
    .getAllByRole('option')
    .map((option) => option.textContent);
}

function choose(value: string) {
  fireEvent.change(operationSelect(), { target: { value } });
}

describe('bloco guiado pela operação', () => {
  it('não mostra a atividade guiada antes de escolher a operação', () => {
    open();

    expect(activityOptions()).not.toContain('Chamar http.operation (versão 1)');
  });

  it('preenche a atividade, a conexão e um campo por dado da operação', () => {
    const commands = open();

    choose('Operation_reservar');

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'n',
      typing: null,
      patch: expect.objectContaining({
        operationRef: 'Operation_reservar',
        activityType: 'http.operation.v1',
        connectionId: 'con-7f3a',
      }),
    });
    const inputs = screen.getByRole('group', { name: 'Entrada da atividade' });
    expect(within(inputs).getAllByRole('listitem')).toHaveLength(7);
    expect(within(inputs).getByText('Código')).toBeDefined();
    expect(
      screen.getByRole('textbox', { name: 'Expressão de cliente' }),
    ).toBeDefined();
  });

  it('mostra a linha do transporte da operação escolhida', () => {
    open();

    choose('Operation_reservar');

    expect(
      screen.getByText('Transporte: POST /produtos/{codigo}/reservas'),
    ).toBeDefined();
  });

  it('tira a atividade guiada quando a operação nova não tem contrato', () => {
    const commands = open({
      operationRef: 'Operation_reservar',
      activityType: 'http.operation.v1',
    });

    choose('Operation_manual');

    expect(commands.updateBlock).toHaveBeenLastCalledWith({
      nodeId: 'n',
      typing: null,
      patch: expect.objectContaining({
        activityType: undefined,
        inputMappings: undefined,
      }),
    });
  });

  it('diz o que falta na atividade guiada que ficou sem operação', () => {
    open({ activityType: 'http.operation.v1' });

    expect(screen.getByText(UNBOUND_ACTIVITY)).toBeDefined();
  });
});
