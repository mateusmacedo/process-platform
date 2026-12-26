import { fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';

import type { ProcessIssue } from '../model/issues';
import { TaskPriorityField } from './task-priority-field';

const LABEL = 'Prioridade';
const EXPRESSION_LABEL = 'Expressão da prioridade';
const CALCULATED = 'etapas.pedido.valor > 10000 ? 1 : 5';

interface HostProps {
  readonly initial?: string;
  readonly issue?: ProcessIssue;
  readonly onSave: (value: string | undefined) => void;
}

/** O bloco do editor, que grava o que o campo devolve. */
function Host({ initial, issue, onSave }: Readonly<HostProps>) {
  const [value, setValue] = useState(initial);
  return (
    <TaskPriorityField
      label={LABEL}
      value={value}
      issue={issue}
      onChange={(next) => {
        onSave(next);
        setValue(next);
      }}
    />
  );
}

function renderField(initial?: string) {
  const onSave = vi.fn<(value: string | undefined) => void>();
  render(<Host initial={initial} onSave={onSave} />);
  return onSave;
}

function level(): HTMLSelectElement {
  return screen.getByLabelText<HTMLSelectElement>(LABEL);
}

function choose(value: string) {
  fireEvent.change(level(), { target: { value } });
}

function expression(): HTMLInputElement {
  return screen.getByLabelText<HTMLInputElement>(EXPRESSION_LABEL);
}

describe('TaskPriorityField', () => {
  it('oferece os onze níveis e o cálculo, e começa pelo padrão', () => {
    renderField();

    const options = Array.from(level().options, (option) => option.textContent);

    expect(options).toHaveLength(12);
    expect(options).toContain('0 (a mais alta)');
    expect(options.at(-1)).toBe('Calcular por expressão');
    expect(level().value).toBe('5');
    expect(screen.queryByLabelText(EXPRESSION_LABEL)).toBeNull();
  });

  it('grava o nível escolhido como texto', () => {
    const onSave = renderField();

    choose('3');

    expect(onSave).toHaveBeenLastCalledWith('3');
    expect(level().value).toBe('3');
  });

  it('abre no nível a prioridade fixa', () => {
    renderField('10');

    expect(level().value).toBe('10');
  });

  it('abre na expressão a prioridade calculada', () => {
    renderField(CALCULATED);

    expect(level().value).toBe('expression');
    expect(expression().value).toBe(CALCULATED);
  });

  it('continua na expressão enquanto ela está vazia', () => {
    const onSave = renderField('3');

    choose('expression');
    expect(expression().value).toBe('3');
    expect(onSave).not.toHaveBeenCalled();

    fireEvent.change(expression(), { target: { value: '' } });
    expect(onSave).toHaveBeenLastCalledWith(undefined);
    expect(level().value).toBe('expression');

    fireEvent.change(expression(), { target: { value: CALCULATED } });
    expect(onSave).toHaveBeenLastCalledWith(CALCULATED);
  });

  it('troca a expressão pelo nível escolhido', () => {
    const onSave = renderField(CALCULATED);

    choose('0');

    expect(onSave).toHaveBeenLastCalledWith('0');
    expect(screen.queryByLabelText(EXPRESSION_LABEL)).toBeNull();
  });

  it('mostra o problema da validação na expressão', () => {
    const issue: ProcessIssue = {
      key: 'priority-expression:step',
      severity: 'error',
      message: 'A prioridade precisa ser um número de 0 a 10.',
      nodeId: 'step',
    };
    render(<Host initial={CALCULATED} issue={issue} onSave={vi.fn()} />);

    expect(expression().getAttribute('aria-invalid')).toBe('true');
    expect(screen.getByText(issue.message)).toBeTruthy();
  });
});
