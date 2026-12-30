import { fireEvent, render, screen } from '@testing-library/react';

import { FieldInput } from '@/app/(painel)/processos/simulation-field-input';

import type { StepField } from './fields';
import { TaskFieldInput } from './task-field-input';

const FIELDS = [
  { id: 's1', label: 'Nome', type: 'text', required: false },
] as const satisfies readonly StepField[];

describe('grupo nos formulários', () => {
  it('a simulação mostra as linhas preenchidas e devolve a edição', () => {
    const onChange = vi.fn();
    render(
      <FieldInput
        field={{
          id: 'g',
          label: 'Sócios',
          type: 'group',
          required: true,
          fields: FIELDS,
        }}
        id="g"
        value={[{ s1: 'Ana' }]}
        onChange={onChange}
      />,
    );

    fireEvent.change(
      screen.getByRole('textbox', {
        name: 'Sócios (obrigatório), linha 1, Nome',
      }),
      {
        target: { value: 'Bia' },
      },
    );

    expect(
      screen.getByRole('group', { name: 'Sócios (obrigatório)' }),
    ).toBeDefined();
    expect(onChange).toHaveBeenLastCalledWith([{ s1: 'Bia' }]);
  });

  // NOTE: a tarefa e a intervenção usam o mesmo controle.
  it('a tarefa começa pelas linhas que a pessoa já tinha preenchido', () => {
    render(
      <TaskFieldInput
        field={{
          id: 'g',
          label: 'Sócios',
          type: 'group',
          required: false,
          fields: FIELDS,
        }}
        value={[{ s1: 'Ana' }, { s1: 'Bia' }]}
        onChange={vi.fn()}
      />,
    );

    expect(
      screen.getAllByRole('textbox', { name: /^Sócios, linha \d+, Nome$/ }),
    ).toHaveLength(2);
  });
});
