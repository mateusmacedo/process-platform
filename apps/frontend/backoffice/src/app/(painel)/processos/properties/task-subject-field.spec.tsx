import { fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';

import type { ProcessIssue } from '../model/issues';
import { TaskSubjectField } from './task-subject-field';

const LABEL = 'Assunto';
const TEXT_LABEL = 'Texto do assunto';
const EXPRESSION_LABEL = 'Expressão do assunto';
const CALCULATED = "'Compra de ' + etapas.pedido.item";

interface HostProps {
  readonly initial?: string;
  readonly issue?: ProcessIssue;
  readonly onSave: (value: string | undefined) => void;
}

/** O bloco do editor, que grava o que o campo devolve. */
function Host({ initial, issue, onSave }: Readonly<HostProps>) {
  const [value, setValue] = useState(initial);
  return (
    <TaskSubjectField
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

function form(): HTMLSelectElement {
  return screen.getByLabelText<HTMLSelectElement>(LABEL);
}

function chooseForm(value: string) {
  fireEvent.change(form(), { target: { value } });
}

function write(label: string, value: string) {
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
}

function written(label: string): string {
  return screen.getByLabelText<HTMLInputElement>(label).value;
}

describe('TaskSubjectField', () => {
  it('começa pelo texto comum, vazio, e diz o que vale sem assunto', () => {
    renderField();

    expect(form().value).toBe('text');
    expect(written(TEXT_LABEL)).toBe('');
    expect(
      screen.getByText(/Sem assunto, vale o nome da etapa\./),
    ).toBeTruthy();
  });

  it('grava o texto comum como expressão, com as aspas, a barra e a quebra de linha escapadas', () => {
    const onSave = renderField();
    const text = "Caixa d'água\nem C:\\notas";

    write(TEXT_LABEL, text);

    expect(onSave).toHaveBeenLastCalledWith(
      String.raw`'Caixa d\'água\nem C:\\notas'`,
    );
    expect(written(TEXT_LABEL)).toBe(text);
  });

  it('abre no texto comum o assunto gravado por ele', () => {
    renderField(String.raw`'Caixa d\'água\nnova'`);

    expect(form().value).toBe('text');
    expect(written(TEXT_LABEL)).toBe("Caixa d'água\nnova");
  });

  it('abre na expressão o assunto calculado', () => {
    renderField(CALCULATED);

    expect(form().value).toBe('expression');
    expect(written(EXPRESSION_LABEL)).toBe(CALCULATED);
  });

  it('tira o assunto quando o texto fica em branco', () => {
    const onSave = renderField("'Revisar'");

    write(TEXT_LABEL, '  ');

    expect(onSave).toHaveBeenLastCalledWith(undefined);
  });

  it('continua na expressão enquanto ela está vazia e mostra como texto o que já estava escrito', () => {
    const onSave = renderField("'Revisar'");

    chooseForm('expression');
    expect(written(EXPRESSION_LABEL)).toBe("'Revisar'");
    expect(onSave).not.toHaveBeenCalled();

    write(EXPRESSION_LABEL, '');
    expect(onSave).toHaveBeenLastCalledWith(undefined);
    expect(form().value).toBe('expression');

    write(EXPRESSION_LABEL, CALCULATED);
    expect(onSave).toHaveBeenLastCalledWith(CALCULATED);
  });

  it('volta para o texto mantendo o que é texto e tirando o que é cálculo', () => {
    const onSave = renderField("'Revisar'");

    chooseForm('expression');
    chooseForm('text');
    expect(written(TEXT_LABEL)).toBe('Revisar');
    expect(onSave).not.toHaveBeenCalled();

    chooseForm('expression');
    write(EXPRESSION_LABEL, CALCULATED);
    chooseForm('text');
    expect(onSave).toHaveBeenLastCalledWith(undefined);
    expect(written(TEXT_LABEL)).toBe('');
  });

  it('limita o texto comum ao tamanho que o assunto aceita', () => {
    renderField();

    const field = screen.getByLabelText<HTMLTextAreaElement>(TEXT_LABEL);

    expect(field.maxLength).toBe(200);
  });

  it('mostra o problema da validação na expressão', () => {
    const issue: ProcessIssue = {
      key: 'subject-expression:step',
      severity: 'error',
      message: 'O assunto usa um dado que não existe.',
      nodeId: 'step',
    };
    render(<Host initial={CALCULATED} issue={issue} onSave={vi.fn()} />);

    const field = screen.getByLabelText(EXPRESSION_LABEL);

    expect(field.getAttribute('aria-invalid')).toBe('true');
    expect(screen.getByText(issue.message)).toBeTruthy();
  });
});
