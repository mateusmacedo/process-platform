import { fireEvent, render, screen } from '@testing-library/react';

import type { BoardStartBinding } from '../model/board';
import { boardProcess } from '../model/process-test-data';
import { BindingGuards } from './binding-guards';

const lanes = [
  { id: 'todo', title: 'A fazer', cards: [] },
  { id: 'doing', title: 'Em andamento', cards: [] },
  { id: 'done', title: 'Concluído', cards: [] },
];
const binding: BoardStartBinding = {
  id: 'start-1',
  laneId: 'doing',
  process: boardProcess(),
  guardedLaneIds: ['done'],
};

function box(name: string): HTMLInputElement {
  return screen.getByRole('checkbox', { name }) as HTMLInputElement;
}

describe('BindingGuards', () => {
  it('mostra uma caixa por coluna, menos a de entrada, com as protegidas marcadas', () => {
    render(
      <BindingGuards binding={binding} lanes={lanes} onChange={vi.fn()} />,
    );

    expect(
      screen.getAllByRole('checkbox').map((item) => item.getAttribute('id')),
    ).toHaveLength(2);
    expect(box('Proteger A fazer').checked).toBe(false);
    expect(box('Proteger Concluído').checked).toBe(true);
    expect(
      screen.queryByRole('checkbox', { name: 'Proteger Em andamento' }),
    ).toBeNull();
  });

  it('protege a coluna marcada e libera a desmarcada', () => {
    const onChange = vi.fn();
    render(
      <BindingGuards binding={binding} lanes={lanes} onChange={onChange} />,
    );

    fireEvent.click(box('Proteger A fazer'));
    fireEvent.click(box('Proteger Concluído'));

    expect(onChange).toHaveBeenNthCalledWith(1, {
      ...binding,
      guardedLaneIds: ['done', 'todo'],
    });
    expect(onChange).toHaveBeenNthCalledWith(2, {
      ...binding,
      guardedLaneIds: undefined,
    });
  });

  it('não mostra nada quando o quadro só tem a coluna de entrada', () => {
    const { container } = render(
      <BindingGuards
        binding={binding}
        lanes={lanes.filter((lane) => lane.id === 'doing')}
        onChange={vi.fn()}
      />,
    );

    expect(container.innerHTML).toBe('');
  });
});
