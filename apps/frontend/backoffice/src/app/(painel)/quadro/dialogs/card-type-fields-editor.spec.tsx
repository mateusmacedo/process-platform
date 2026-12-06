import { fireEvent, screen } from '@testing-library/react';

import {
  change,
  click,
  form,
  lastFields,
  renderEditor,
  STATE,
  sent,
  VALUE,
} from './card-type-fields-test-kit';

describe('CardTypeFieldsEditor', () => {
  it('mostra o tipo sem campos e o formulário do campo novo', () => {
    renderEditor();

    expect(screen.getByText('Este tipo ainda não tem campos.')).toBeTruthy();
    expect(screen.getByRole('form', { name: 'Novo campo' })).toBeTruthy();
  });

  it('cria o campo de texto com o nome tirado do rótulo, obrigatório e com valor inicial', async () => {
    renderEditor();

    await change({ label: 'Rótulo', value: 'Nota fiscal' });
    await change({ label: 'Valor inicial', value: 'NF-' });
    fireEvent.click(form().getByLabelText('Obrigatório'));
    await click('Adicionar campo');

    expect(sent).toEqual([
      {
        typeId: 't-1',
        fields: [
          {
            name: 'nota_fiscal',
            title: 'Nota fiscal',
            type: 'string',
            date: undefined,
            options: undefined,
            defaultValue: 'NF-',
            required: true,
          },
        ],
      },
    ]);
    expect(
      screen.getByRole('group', { name: 'Campos de Pedido' }).textContent,
    ).toContain('Nota fiscal (Texto, obrigatório)');
    expect((form().getByLabelText('Rótulo') as HTMLInputElement).value).toBe(
      '',
    );
  });

  it('cria a lista de opções, sem as linhas vazias, com uma delas como valor inicial', async () => {
    renderEditor();

    await change({ label: 'Rótulo', value: 'Prioridade' });
    await change({ label: 'Formato', value: 'options' });
    await change({
      label: 'Opções, uma por linha',
      value: 'Alta\n\n Baixa \n',
    });
    await change({ label: 'Valor inicial', value: 'Baixa' });
    await click('Adicionar campo');

    expect(lastFields()).toMatchObject([
      {
        name: 'prioridade',
        type: 'string',
        options: ['Alta', 'Baixa'],
        defaultValue: 'Baixa',
      },
    ]);
  });

  it('dá a cada formato o tipo e o valor inicial dele: sim ou não, número e data', async () => {
    renderEditor();

    await change({ label: 'Rótulo', value: 'Urgente' });
    await change({ label: 'Formato', value: 'boolean' });
    await change({ label: 'Valor inicial', value: 'true' });
    await click('Adicionar campo');
    await change({ label: 'Rótulo', value: 'Valor' });
    await change({ label: 'Formato', value: 'number' });
    await change({ label: 'Valor inicial', value: '12.5' });
    await click('Adicionar campo');
    await change({ label: 'Rótulo', value: 'Entrega' });
    await change({ label: 'Formato', value: 'date' });
    await change({ label: 'Valor inicial', value: '2026-12-01' });
    await click('Adicionar campo');

    expect(lastFields()).toMatchObject([
      { name: 'urgente', type: 'boolean', defaultValue: true },
      { name: 'valor', type: 'number', defaultValue: 12.5 },
      {
        name: 'entrega',
        type: 'string',
        date: true,
        defaultValue: '2026-12-01',
      },
    ]);
  });

  it('dá outro nome ao campo novo de rótulo repetido', async () => {
    renderEditor({ initial: [VALUE] });

    await change({ label: 'Rótulo', value: 'Valor' });
    await click('Adicionar campo');

    expect(lastFields().map((field) => field.name)).toEqual([
      'valor',
      'valor_2',
    ]);
  });

  it('não grava sem rótulo nem a lista sem opções, e tira o aviso quando a pessoa corrige', async () => {
    renderEditor();

    await change({ label: 'Formato', value: 'options' });
    await click('Adicionar campo');

    expect(lastFields()).toEqual([]);
    expect(screen.getByText('Dê um rótulo ao campo.')).toBeTruthy();
    expect(
      screen.getByText('Escreva ao menos uma opção, uma por linha.'),
    ).toBeTruthy();

    await change({ label: 'Rótulo', value: 'Estado' });
    await change({ label: 'Opções, uma por linha', value: 'Aberto' });

    expect(screen.queryByText('Dê um rótulo ao campo.')).toBeNull();
    expect(
      screen.queryByText('Escreva ao menos uma opção, uma por linha.'),
    ).toBeNull();
  });

  it('edita o campo pelo nome dele, no mesmo lugar, e volta ao campo novo ao cancelar', async () => {
    renderEditor({ initial: [VALUE, STATE] });

    await click('Editar o campo Estado');
    const editing = form('Editar o campo Estado');
    expect(
      (editing.getByLabelText('Opções, uma por linha') as HTMLTextAreaElement)
        .value,
    ).toBe('Aberto\nFechado');
    await change({
      label: 'Rótulo',
      value: 'Situação',
      form: 'Editar o campo Estado',
    });
    await click('Salvar campo');

    expect(lastFields()).toMatchObject([
      { name: 'valor' },
      { name: 'estado', title: 'Situação', options: ['Aberto', 'Fechado'] },
    ]);
    expect(screen.getByRole('form', { name: 'Novo campo' })).toBeTruthy();

    await click('Editar o campo Valor');
    await click('Cancelar');

    expect(screen.getByRole('form', { name: 'Novo campo' })).toBeTruthy();
    expect(sent).toHaveLength(1);
  });

  it('muda o campo de lugar, sem subir o primeiro nem descer o último', async () => {
    renderEditor({ initial: [VALUE, STATE] });

    expect(
      (
        screen.getByRole('button', {
          name: 'Subir o campo Valor',
        }) as HTMLButtonElement
      ).disabled,
    ).toBe(true);
    expect(
      (
        screen.getByRole('button', {
          name: 'Descer o campo Estado',
        }) as HTMLButtonElement
      ).disabled,
    ).toBe(true);

    await click('Descer o campo Valor');
    expect(lastFields().map((field) => field.name)).toEqual([
      'estado',
      'valor',
    ]);

    await click('Subir o campo Valor');
    expect(lastFields().map((field) => field.name)).toEqual([
      'valor',
      'estado',
    ]);
  });

  it('remove o campo', async () => {
    renderEditor({ initial: [VALUE, STATE] });

    await click('Remover o campo Valor');

    expect(lastFields().map((field) => field.name)).toEqual(['estado']);
    expect(screen.queryByText('Valor')).toBeNull();
  });
});
