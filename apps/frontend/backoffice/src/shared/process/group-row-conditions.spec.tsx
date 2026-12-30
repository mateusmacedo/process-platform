import { fireEvent, render, screen } from '@testing-library/react';

import { celFormRules } from './cel-form-rules';
import type { StepField } from './fields';
import { visibleFields } from './form-visibility';
import { GroupFieldInput } from './group-field-input';
import { readGroup } from './group-rows';

const FIELDS: readonly StepField[] = [
  { id: 't', label: 'Tipo', key: 'tipo', type: 'text', required: false },
  {
    id: 'g',
    label: 'Sócios',
    type: 'group',
    required: false,
    fields: [
      {
        id: 's1',
        label: 'Pessoa',
        key: 'pessoa',
        type: 'text',
        required: false,
      },
      {
        id: 's2',
        label: 'CNPJ',
        key: 'cnpj',
        type: 'text',
        required: true,
        visibleWhen: 'linha.pessoa == "PJ"',
      },
      {
        id: 's3',
        label: 'Filial',
        key: 'filial',
        type: 'text',
        required: false,
        visibleWhen: 'formulario.tipo == "matriz"',
      },
    ],
  },
];

function groupFor(type: string): StepField {
  const shown = visibleFields({
    fields: FIELDS,
    values: { t: type },
    rules: celFormRules,
  });
  return shown[1] as StepField;
}

function inRow(name: string): HTMLElement | null {
  return screen.queryByRole('textbox', { name });
}

describe('condição de linha do grupo', () => {
  it('mostra o subcampo pela resposta da própria linha e do topo', () => {
    render(
      <GroupFieldInput
        field={groupFor('matriz')}
        initial={[{ s1: 'PJ' }, { s1: 'PF' }]}
        onChange={vi.fn()}
      />,
    );

    expect(inRow('Sócios, linha 1, CNPJ')).not.toBeNull();
    expect(inRow('Sócios, linha 2, CNPJ')).toBeNull();
    expect(inRow('Sócios, linha 2, Filial')).not.toBeNull();
  });

  it('esconde o subcampo quando o topo não atende', () => {
    render(<GroupFieldInput field={groupFor('outra')} onChange={vi.fn()} />);

    expect(inRow('Sócios, linha 1, Filial')).toBeNull();
  });

  it('não move o foco quando o subcampo aparece', () => {
    render(<GroupFieldInput field={groupFor('matriz')} onChange={vi.fn()} />);
    const person = screen.getByRole('textbox', {
      name: 'Sócios, linha 1, Pessoa',
    });
    person.focus();

    fireEvent.change(person, { target: { value: 'PJ' } });

    expect(inRow('Sócios, linha 1, CNPJ')).not.toBeNull();
    expect(document.activeElement).toBe(person);
  });

  it('deixa fora do envio o subcampo escondido e recusa a linha só com ele', () => {
    const field = groupFor('outra');

    const sent = readGroup({
      field,
      value: [{ s1: 'PF', s2: '11' }, { s2: '22' }],
    });

    expect(sent.state).toBe('invalid');
    expect(sent).toMatchObject({
      problems: [{ row: 1, fieldId: '', kind: 'hidden-only' }],
    });
  });
});
