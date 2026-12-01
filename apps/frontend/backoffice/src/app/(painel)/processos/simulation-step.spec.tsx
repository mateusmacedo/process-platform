import { fireEvent, render, screen } from '@testing-library/react';

import type { ActiveStep } from '@/shared/process/engine-active';
import type { PlanStep } from '@/shared/process/plan';

import { SimulationStep } from './simulation-step';

const token = { id: 't1', stepRef: 'a', since: '2026-11-29T10:00:00.000Z' };

function stepOf(overrides: Partial<PlanStep> = {}): PlanStep {
  return { id: 'a', kind: 'task', label: 'Etapa A', exits: [], ...overrides };
}

function activeOf(overrides: Partial<ActiveStep> = {}): ActiveStep {
  return {
    token,
    step: stepOf(),
    trail: [],
    state: 'pending',
    choices: [],
    multiple: false,
    events: [],
    canDelegate: false,
    ...overrides,
  };
}

describe('SimulationStep', () => {
  it('preenche os campos de cada tipo e conclui com a observação', () => {
    const onAct = vi.fn();
    render(
      <ul>
        <SimulationStep
          active={activeOf({
            resolution: 'complete',
            step: stepOf({
              fields: [
                { id: 'n', label: 'Valor', type: 'number', required: false },
                { id: 'd', label: 'Data', type: 'date', required: false },
                {
                  id: 'l',
                  label: 'Texto longo',
                  type: 'long-text',
                  required: false,
                },
                {
                  id: 'c',
                  label: 'Lista',
                  type: 'choice',
                  required: false,
                  options: ['A', 'B'],
                },
                { id: 'x', label: 'Marca', type: 'checkbox', required: false },
              ],
            }),
          })}
          onAct={onAct}
        />
      </ul>,
    );

    fireEvent.change(screen.getByLabelText('Valor'), {
      target: { value: '10' },
    });
    fireEvent.change(screen.getByLabelText('Data'), {
      target: { value: '2026-12-01' },
    });
    fireEvent.change(screen.getByLabelText('Texto longo'), {
      target: { value: 'oi' },
    });
    fireEvent.change(screen.getByLabelText('Lista'), {
      target: { value: 'B' },
    });
    fireEvent.click(screen.getByLabelText('Marca'));
    fireEvent.change(screen.getByLabelText('Observação'), {
      target: { value: ' ok ' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Concluir' }));

    expect(onAct).toHaveBeenCalledWith({
      kind: 'complete',
      tokenId: 't1',
      note: 'ok',
      values: { n: '10', d: '2026-12-01', l: 'oi', c: 'B', x: true },
    });
  });

  it('escolhe vários caminhos e aciona a exceção', () => {
    const onAct = vi.fn();
    render(
      <ul>
        <SimulationStep
          active={activeOf({
            resolution: 'choose',
            multiple: true,
            choices: [
              { id: 'a', meaning: 'branch', label: 'Jurídico' },
              { id: 'b', meaning: 'branch', label: 'Fiscal' },
            ],
            events: [
              {
                event: {
                  id: 'late',
                  label: 'Atrasou',
                  trigger: 'timeout',
                  interrupting: true,
                },
              },
            ],
          })}
          onAct={onAct}
        />
      </ul>,
    );

    const go = screen.getByRole('button', {
      name: 'Seguir pelos marcados',
    }) as HTMLButtonElement;
    expect(go.disabled).toBe(true);
    fireEvent.click(screen.getByLabelText('Jurídico'));
    fireEvent.click(screen.getByLabelText('Fiscal'));
    fireEvent.click(screen.getByLabelText('Fiscal'));
    fireEvent.click(go);
    fireEvent.click(screen.getByRole('button', { name: 'Exceção: Atrasou' }));

    expect(onAct.mock.calls).toEqual([
      [
        {
          kind: 'choose',
          tokenId: 't1',
          note: undefined,
          values: {},
          exitIds: ['a'],
        },
      ],
      [{ kind: 'raise', tokenId: 't1', note: undefined, eventId: 'late' }],
    ]);
  });

  it('mostra a etapa que espera os outros caminhos, sem ações', () => {
    render(
      <ul>
        <SimulationStep
          active={activeOf({ state: 'waiting' })}
          onAct={vi.fn()}
        />
      </ul>,
    );

    expect(
      screen.getByText('Esperando os outros caminhos chegarem.'),
    ).toBeTruthy();
    expect(screen.queryByRole('button')).toBeNull();
  });
});
