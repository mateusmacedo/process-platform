import { fireEvent, render, screen, within } from '@testing-library/react';

import { end, planOf, step } from '@/shared/process/engine-test-kit';

import type { BoardStartBinding } from '../model/board';
import { boardProcess } from '../model/process-test-data';
import { BindingMilestones } from './binding-milestones';
import { StartBindingsField } from './start-bindings-field';

const lanes = [
  { id: 'todo', title: 'A fazer', cards: [] },
  { id: 'doing', title: 'Em andamento', cards: [] },
  { id: 'done', title: 'Concluído', cards: [] },
];
const plan = planOf([
  step({ id: 'start', kind: 'start', to: 'a' }),
  step({ id: 'a', to: 'end', data: { milestone: 'Em revisão' } }),
  { ...end({ id: 'end' }), milestone: 'Aprovado' },
]);
const binding: BoardStartBinding = {
  id: 'start-1',
  laneId: 'doing',
  process: boardProcess(plan),
  milestones: [{ milestone: 'Aprovado', laneId: 'done' }],
};

/** O seletor da coluna de destino do marco. */
function field(milestone: string): HTMLSelectElement {
  return screen.getByLabelText(
    `Marco ${milestone}: coluna de destino`,
  ) as HTMLSelectElement;
}

describe('BindingMilestones', () => {
  it('mostra a coluna de cada marco e oferece todas as colunas, inclusive a de conclusão', () => {
    render(
      <BindingMilestones binding={binding} lanes={lanes} onChange={vi.fn()} />,
    );
    const review = field('Em revisão');
    const approved = field('Aprovado');

    expect(review.value).toBe('');
    expect(approved.value).toBe('done');
    expect(
      within(review)
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['Não mover o card', 'A fazer', 'Em andamento', 'Concluído']);
  });

  it('liga o marco à coluna escolhida e desliga com "Não mover o card"', () => {
    const onChange = vi.fn();
    render(
      <BindingMilestones binding={binding} lanes={lanes} onChange={onChange} />,
    );

    fireEvent.change(field('Em revisão'), { target: { value: 'todo' } });
    fireEvent.change(field('Aprovado'), { target: { value: '' } });

    expect(onChange).toHaveBeenNthCalledWith(1, {
      ...binding,
      milestones: [
        { milestone: 'Aprovado', laneId: 'done' },
        { milestone: 'Em revisão', laneId: 'todo' },
      ],
    });
    expect(onChange).toHaveBeenNthCalledWith(2, {
      ...binding,
      milestones: undefined,
    });
  });

  it('não mostra nada para o processo sem marco', () => {
    const { container } = render(
      <BindingMilestones
        binding={{ ...binding, process: boardProcess(), milestones: undefined }}
        lanes={lanes}
        onChange={vi.fn()}
      />,
    );

    expect(container.innerHTML).toBe('');
  });
});

describe('StartBindingsField com marcos', () => {
  it('troca na lista o vínculo cujo marco mudou de coluna', () => {
    const other: BoardStartBinding = {
      id: 'start-2',
      laneId: 'todo',
      process: boardProcess(),
    };
    const onChange = vi.fn();
    render(
      <StartBindingsField
        lanes={lanes}
        doneLaneId="done"
        cardTypes={[]}
        bindings={[other, binding]}
        onChange={onChange}
      />,
    );

    fireEvent.change(field('Em revisão'), { target: { value: 'doing' } });

    expect(onChange).toHaveBeenCalledWith([
      other,
      {
        ...binding,
        milestones: [
          { milestone: 'Aprovado', laneId: 'done' },
          { milestone: 'Em revisão', laneId: 'doing' },
        ],
      },
    ]);
  });
});
