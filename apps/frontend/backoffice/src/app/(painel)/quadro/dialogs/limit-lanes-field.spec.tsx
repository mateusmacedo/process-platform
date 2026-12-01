import { fireEvent, render, screen } from '@testing-library/react';

import { LimitLanesField } from './limit-lanes-field';

const lanes = [
  { id: 'todo', title: 'A fazer', cards: [] },
  { id: 'doing', title: 'Em andamento', cards: [] },
  { id: 'done', title: 'Concluído', cards: [] },
];

describe('LimitLanesField', () => {
  it('marca e desmarca as colunas, sem escolha na de conclusão', () => {
    const onChange = vi.fn();
    render(
      <LimitLanesField
        lanes={lanes}
        doneLaneId="done"
        laneIds={['doing', 'done']}
        onChange={onChange}
      />,
    );

    const done = screen.getByLabelText(
      'Concluído (a coluna de conclusão não usa limite)',
    ) as HTMLInputElement;
    expect(done.checked).toBe(false);
    expect(done.disabled).toBe(true);

    fireEvent.click(screen.getByLabelText('A fazer'));
    fireEvent.click(screen.getByLabelText('Em andamento'));

    expect(onChange.mock.calls).toEqual([
      [['doing', 'done', 'todo']],
      [['done']],
    ]);
  });
});
