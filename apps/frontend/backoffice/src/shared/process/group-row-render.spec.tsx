import { fireEvent, render, screen } from '@testing-library/react';

import type { GroupRow, StepField } from './fields';
import type { GroupCellProps } from './group-cell';
import { GroupFieldInput } from './group-field-input';

const drawn: string[] = [];

vi.mock('./group-cell', () => ({
  GroupCell: (props: GroupCellProps) => {
    drawn.push(props.accessibleName);
    return (
      <input
        aria-label={props.accessibleName}
        value={String(props.value ?? '')}
        onChange={(event) => props.onChange(event.target.value)}
      />
    );
  },
}));

const COLUMNS = 20;
const ROWS = 50;

const FIELD: StepField = {
  id: 'g',
  label: 'Sócios',
  type: 'group',
  required: false,
  fields: Array.from({ length: COLUMNS }, (_, index) => ({
    id: `s${index + 1}`,
    label: `Coluna ${index + 1}`,
    type: 'text' as const,
    required: false,
  })),
};

describe('GroupFieldInput: redesenho', () => {
  it('digitar numa célula não redesenha as células das outras linhas', () => {
    const rows: readonly GroupRow[] = Array.from({ length: ROWS }, () => ({}));
    render(<GroupFieldInput field={FIELD} initial={rows} onChange={vi.fn()} />);
    expect(drawn).toHaveLength(ROWS * COLUMNS);
    drawn.length = 0;

    fireEvent.change(screen.getByLabelText('Sócios, linha 7, Coluna 3'), {
      target: { value: 'a' },
    });

    expect(drawn).toHaveLength(COLUMNS);
    expect(drawn.every((name) => name.startsWith('Sócios, linha 7,'))).toBe(
      true,
    );
  });
});
