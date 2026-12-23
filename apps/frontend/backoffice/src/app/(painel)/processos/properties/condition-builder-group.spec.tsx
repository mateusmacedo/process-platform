import { fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';

import type { OfferedStep } from '../model/data-catalog';
import { ConditionBuilder } from './condition-builder';

const steps: readonly OfferedStep[] = [
  {
    nodeId: 'n',
    key: 'cadastro',
    name: 'Cadastro',
    data: [
      { key: 'socios', label: 'Sócios', type: 'group', fieldId: 'g' },
      { key: 'total', label: 'Total', type: 'number', fieldId: 't' },
    ],
  },
];

interface HarnessProps {
  readonly initial: string;
  readonly onChange: (written: string) => void;
}

function Harness({ initial, onChange }: Readonly<HarnessProps>) {
  const [expression, setExpression] = useState(initial);
  return (
    <ConditionBuilder
      name="Sim"
      expression={expression}
      steps={steps}
      optionsOf={() => []}
      onChange={(written) => {
        setExpression(written);
        onChange(written);
      }}
      onPick={vi.fn()}
    />
  );
}

function renderBuilder(initial: string) {
  const onChange = vi.fn<(written: string) => void>();
  render(<Harness initial={initial} onChange={onChange} />);
  return onChange;
}

function select(name: string): HTMLSelectElement {
  return screen.getByLabelText<HTMLSelectElement>(name);
}

const DATA = 'Dado da condição do ramo Sim';
const COMPARISON = 'Comparação da condição do ramo Sim';
const VALUE = 'Valor da condição do ramo Sim';

describe('ConditionBuilder com grupo', () => {
  it('escreve a presença de linhas, sem pedir valor', () => {
    const onChange = renderBuilder('');

    fireEvent.change(select(DATA), { target: { value: 'cadastro.socios' } });

    expect(onChange).toHaveBeenLastCalledWith('has(etapas.cadastro.socios)');
    expect(screen.queryByLabelText(VALUE)).toBeNull();
    fireEvent.change(select(COMPARISON), { target: { value: 'empty' } });
    expect(onChange).toHaveBeenLastCalledWith('!has(etapas.cadastro.socios)');
  });

  it('relê a condição escrita sobre o grupo', () => {
    renderBuilder('!has(etapas.cadastro.socios)');

    expect(select(DATA).value).toBe('cadastro.socios');
    expect(select(COMPARISON).value).toBe('empty');
  });

  it('deixa no modo de texto a presença de um dado que se compara', () => {
    renderBuilder('has(etapas.cadastro.total)');

    expect(select(DATA).value).toBe('');
  });
});
