import { fireEvent, render, screen } from '@testing-library/react';

import type { CardFieldDefinition } from '../model/card-field-types';
import { CardFieldInput } from './card-field-input';

function field(params: Partial<CardFieldDefinition>): CardFieldDefinition {
  return {
    name: 'campo',
    title: 'Campo',
    type: 'string',
    required: false,
    ...params,
  };
}

describe('CardFieldInput', () => {
  it('grava o texto ao sair do campo só quando ele mudou, e tira o valor vazio', () => {
    const onSave = vi.fn();
    render(<CardFieldInput field={field({})} value="NF-1" onSave={onSave} />);
    const input = screen.getByLabelText('Campo');

    fireEvent.blur(input);
    fireEvent.change(input, { target: { value: ' NF-2 ' } });
    fireEvent.blur(input);
    fireEvent.change(input, { target: { value: '' } });
    fireEvent.blur(input);

    expect(onSave.mock.calls).toEqual([['NF-2'], [null]]);
  });

  it('grava o número como número', () => {
    const onSave = vi.fn();
    render(
      <CardFieldInput
        field={field({ type: 'number', title: 'Valor', required: true })}
        value={undefined}
        onSave={onSave}
      />,
    );
    const input = screen.getByLabelText('Valor (obrigatório)');

    fireEvent.change(input, { target: { value: '12.5' } });
    fireEvent.blur(input);

    expect(onSave).toHaveBeenCalledWith(12.5);
  });

  it('mostra a data como campo de data e marca a recusa do serviço', () => {
    render(
      <CardFieldInput
        field={field({ title: 'Entrega', date: true })}
        value="2026-12-01"
        refusal="data fora do calendário"
        onSave={vi.fn()}
      />,
    );
    const input = screen.getByLabelText('Entrega');

    expect(input.getAttribute('type')).toBe('date');
    expect(input.classList.contains('is-invalid')).toBe(true);
    expect(screen.getByText('data fora do calendário')).toBeTruthy();
  });

  it('escolhe uma das opções, ou nenhuma, na lista', () => {
    const onSave = vi.fn();
    render(
      <CardFieldInput
        field={field({ title: 'Nível', type: 'number', options: [1, 2] })}
        value={1}
        onSave={onSave}
      />,
    );
    const select = screen.getByLabelText('Nível');

    fireEvent.change(select, { target: { value: '2' } });
    fireEvent.change(select, { target: { value: '' } });

    expect(onSave.mock.calls).toEqual([[2], [null]]);
  });

  it('marca e desmarca o sim ou não, com a recusa embaixo', () => {
    const onSave = vi.fn();
    render(
      <CardFieldInput
        field={field({ title: 'Urgente', type: 'boolean' })}
        value={false}
        refusal="valor de outro tipo"
        onSave={onSave}
      />,
    );

    fireEvent.click(screen.getByRole('checkbox', { name: 'Urgente' }));

    expect(onSave).toHaveBeenCalledWith(true);
    expect(screen.getByRole('alert').textContent).toBe('valor de outro tipo');
  });
});
