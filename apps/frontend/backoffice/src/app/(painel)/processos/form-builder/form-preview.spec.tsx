import { fireEvent, render, screen } from '@testing-library/react';

import { NOT_CHECKED_HERE } from '@/shared/process/field-check';
import type { StepField } from '@/shared/process/fields';

import { amount, note, origin } from './form-builder-test-kit';
import { FormPreview } from './form-preview';

function renderPreview(fields: readonly StepField[]) {
  render(<FormPreview kind="human-task" fields={fields} />);
}

const fields: readonly StepField[] = [
  { id: 'title', label: 'Título', type: 'text', required: false },
  note,
  amount,
  { id: 'due', label: 'Prazo', type: 'date', required: false },
  origin,
  { id: 'urgent', label: 'Urgente', type: 'checkbox', required: false },
  {
    id: 'items',
    label: 'Itens',
    type: 'list',
    itemType: 'text',
    required: false,
  },
];

function control(label: string): HTMLInputElement {
  return screen.getByLabelText<HTMLInputElement>(label);
}

describe('FormPreview', () => {
  it.each([
    { label: 'Título', tag: 'INPUT', type: 'text' },
    { label: 'Observação', tag: 'TEXTAREA', type: 'textarea' },
    { label: 'Valor aprovado', tag: 'INPUT', type: 'number' },
    { label: 'Prazo', tag: 'INPUT', type: 'date' },
    { label: 'Origem do pedido', tag: 'SELECT', type: 'select-one' },
    { label: 'Urgente', tag: 'INPUT', type: 'checkbox' },
  ])('mostra "$label" com o controle da tarefa', ({ label, tag, type }) => {
    renderPreview(fields);

    expect(control(label).tagName).toBe(tag);
    expect(control(label).type).toBe(type);
  });

  it('mostra a lista de valores como um grupo com os itens', () => {
    renderPreview(fields);

    expect(screen.getByRole('group', { name: 'Itens' })).toBeTruthy();
  });

  it('guarda na tela o que se digita em cada campo', () => {
    renderPreview(fields);

    fireEvent.change(control('Título'), { target: { value: 'Compra' } });
    fireEvent.change(control('Origem do pedido'), {
      target: { value: 'Site' },
    });
    fireEvent.click(control('Urgente'));

    expect(control('Título').value).toBe('Compra');
    expect(control('Origem do pedido').value).toBe('Site');
    expect(control('Urgente').checked).toBe(true);
  });

  it('avisa quais campos ainda não aparecem na tarefa', () => {
    renderPreview([
      amount,
      { id: 'blank', label: '', type: 'text', required: false },
      { id: 'reason', label: 'Motivo', type: 'choice', required: false },
    ]);

    expect(
      screen.getByText('Fora da tarefa, confira: Campo 2, Motivo.'),
    ).toBeTruthy();
  });

  it('cita os campos que começam com um valor calculado', () => {
    renderPreview([{ ...amount, initial: 'etapas.pedido.valor' }]);

    expect(
      screen.getByText('Com valor calculado na tarefa: Valor aprovado.'),
    ).toBeTruthy();
  });

  it('não avisa nada quando todos os campos estão completos', () => {
    renderPreview([amount, origin]);

    expect(screen.queryByText(/Fora da tarefa/)).toBeNull();
    expect(screen.queryByText(/valor calculado/)).toBeNull();
    expect(screen.queryByText('Nenhum campo para mostrar.')).toBeNull();
  });

  it('diz que a prévia não confere o valor na API', () => {
    renderPreview([
      {
        id: 'cnpj',
        label: 'CNPJ',
        type: 'text',
        required: false,
        check: {
          connectionId: 'conn-1',
          path: '/cnpj/{valor}',
          message: 'CNPJ não encontrado.',
          whenUnavailable: 'allow',
        },
      },
    ]);

    expect(screen.getByText(NOT_CHECKED_HERE)).toBeTruthy();
  });

  it('diz que não há campo para mostrar quando o bloco não tem nenhum', () => {
    renderPreview([]);

    expect(screen.getByText('Nenhum campo para mostrar.')).toBeTruthy();
  });
});
