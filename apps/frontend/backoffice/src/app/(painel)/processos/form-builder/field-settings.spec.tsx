import { fireEvent, screen } from '@testing-library/react';

import type { StepField } from '@/shared/process/fields';

import {
  amount,
  change,
  input,
  issueOf,
  origin,
  problemOf,
  renderSettings,
  STEP_ID,
} from './form-builder-test-kit';

function select(name: string): HTMLSelectElement {
  return screen.getByLabelText<HTMLSelectElement>(name);
}

function optionTexts(name: string): string[] {
  return [...select(name).options].map((option) => option.text);
}

const quantities: StepField = {
  id: 'items',
  label: 'Quantidades',
  type: 'list',
  itemType: 'text',
  required: false,
};

describe('propriedades do campo: nome, tipo e obrigatoriedade', () => {
  it.each([
    { field: amount, type: 'number', required: true },
    { field: origin, type: 'choice', required: false },
  ])('mostra os de "$field.label"', ({ field, type, required }) => {
    renderSettings({ field });

    expect(input('Nome do campo 1').value).toBe(field.label);
    expect(select(`Tipo do campo ${field.label}`).value).toBe(type);
    expect(input(`Campo ${field.label} obrigatório`).checked).toBe(required);
  });

  it('lista os tipos de campo em PT-BR', () => {
    renderSettings({ field: amount });

    expect(optionTexts('Tipo do campo Valor aprovado')).toEqual([
      'Texto curto',
      'Texto longo',
      'Número',
      'Data',
      'Lista de opções',
      'Lista de valores',
      'Caixa de marcação',
      'Grupo que se repete',
      'Arquivo',
    ]);
  });

  it.each([
    { control: 'Nome do campo 1', value: 'Valor', patch: { label: 'Valor' } },
    {
      control: 'Tipo do campo Valor aprovado',
      value: 'choice',
      patch: { type: 'choice' },
    },
  ])('grava a mudança em "$control"', ({ control, value, patch }) => {
    const onChange = renderSettings({ field: amount });

    change({ name: control, value });

    expect(onChange).toHaveBeenCalledExactlyOnceWith(patch);
  });

  it('grava a obrigatoriedade', () => {
    const onChange = renderSettings({ field: amount });

    fireEvent.click(input('Campo Valor aprovado obrigatório'));

    expect(onChange).toHaveBeenCalledExactlyOnceWith({ required: false });
  });

  it('ignora um tipo que não está na lista', () => {
    const onChange = renderSettings({ field: amount });

    change({ name: 'Tipo do campo Valor aprovado', value: 'color' });

    expect(onChange).not.toHaveBeenCalled();
  });

  it.each([
    {
      problem: 'sem nome',
      field: { ...amount, id: 'blank', label: ' ' },
      control: 'Nome do campo 2',
      message: 'Dê um nome ao campo.',
    },
    {
      problem: 'com o nome repetido',
      field: { ...amount, id: 'again', label: 'valor aprovado' },
      control: 'Nome do campo 2',
      message: 'Já existe um campo com este nome.',
    },
    {
      problem: 'de lista sem opções',
      field: { ...origin, id: 'empty', label: 'Motivo', options: undefined },
      control: 'Opções do campo Motivo',
      message: 'Escreva ao menos uma opção.',
    },
  ])(
    'avisa o campo $problem, no controle dele',
    ({ field, control, message }) => {
      renderSettings({ field, before: [amount] });

      expect(problemOf(control)).toBe(message);
    },
  );

  it('não avisa nada no campo completo', () => {
    renderSettings({ field: origin, before: [amount] });

    expect(screen.queryByText('Dê um nome ao campo.')).toBeNull();
    expect(screen.queryByText('Já existe um campo com este nome.')).toBeNull();
    expect(screen.queryByText('Escreva ao menos uma opção.')).toBeNull();
    expect(input('Nome do campo 2').hasAttribute('aria-invalid')).toBe(false);
  });

  it('manda, com o nome, a chave que o campo tinha ao entrar nele', () => {
    const onChange = renderSettings({ field: { ...amount, key: 'aprovado' } });
    fireEvent.focus(input('Nome do campo 1'));

    change({ name: 'Nome do campo 1', value: 'Valor final' });

    expect(onChange).toHaveBeenCalledExactlyOnceWith({
      label: 'Valor final',
      key: 'aprovado',
    });
  });
});

describe('propriedades do campo: opções e itens', () => {
  it('edita as opções da lista, uma por linha', () => {
    const onChange = renderSettings({ field: origin });
    const options = 'Opções do campo Origem do pedido';
    expect(input(options).value).toBe('Loja\nSite');

    change({ name: options, value: 'Loja\nSite\nTelefone' });

    expect(onChange).toHaveBeenCalledExactlyOnceWith({
      options: ['Loja', 'Site', 'Telefone'],
    });
  });

  it('abre vazio o texto das opções da lista que não tem nenhuma', () => {
    renderSettings({ field: { ...origin, options: undefined } });

    expect(input('Opções do campo Origem do pedido').value).toBe('');
  });

  it('não pede opções nem tipo dos itens num campo que não os tem', () => {
    renderSettings({ field: amount });

    expect(
      screen.queryByLabelText('Opções do campo Valor aprovado'),
    ).toBeNull();
    expect(
      screen.queryByLabelText('Tipo dos itens do campo Valor aprovado'),
    ).toBeNull();
  });

  it('escolhe o tipo dos itens da lista de valores', () => {
    const onChange = renderSettings({ field: quantities });
    const itemType = 'Tipo dos itens do campo Quantidades';
    expect(optionTexts(itemType)).toEqual([
      'Itens: Texto',
      'Itens: Número',
      'Itens: Data',
    ]);

    change({ name: itemType, value: 'number' });
    change({ name: itemType, value: 'cor' });

    expect(onChange).toHaveBeenCalledExactlyOnceWith({ itemType: 'number' });
    expect(screen.queryByLabelText('Opções do campo Quantidades')).toBeNull();
  });

  it('pede o tipo dos itens da lista sem ele e mostra ali o problema da validação', () => {
    const message =
      'Pedido: a lista "Datas" precisa do tipo dos itens: texto, número ou data.';

    renderSettings({
      field: { id: 'dates', label: 'Datas', type: 'list', required: false },
      issues: [
        issueOf({ key: `invalid-list-item-type:dates:${STEP_ID}`, message }),
      ],
    });

    expect(select('Tipo dos itens do campo Datas').value).toBe('');
    expect(optionTexts('Tipo dos itens do campo Datas')[0]).toBe(
      'Escolha o tipo dos itens',
    );
    expect(problemOf('Tipo dos itens do campo Datas')).toBe(message);
  });
});

describe('propriedades do campo no "para cada"', () => {
  it('não oferece a lista de valores', () => {
    renderSettings({ field: amount, kind: 'for-each' });

    expect(optionTexts('Tipo do campo Valor aprovado')).not.toContain(
      'Lista de valores',
    );
  });

  it('mantém a lista de valores que já está e mostra o problema dela junto do tipo', () => {
    const message = 'Pedido: o resultado de cada item não pode ser uma lista.';

    renderSettings({
      field: quantities,
      kind: 'for-each',
      issues: [
        issueOf({ key: `for-each-list-field:items:${STEP_ID}`, message }),
      ],
    });

    expect(select('Tipo do campo Quantidades').value).toBe('list');
    expect(screen.getByText(message)).toBeTruthy();
  });
});

describe('propriedades do resultado de um script', () => {
  it('pede o nome, o tipo e a chave, e não o que vale só para quem preenche', () => {
    renderSettings({ field: amount, kind: 'script-task' });

    expect(screen.getByLabelText('Nome do campo 1')).toBeTruthy();
    expect(
      screen.getByLabelText('Chave nas expressões do campo Valor aprovado'),
    ).toBeTruthy();
    expect(
      screen.queryByLabelText('Campo Valor aprovado obrigatório'),
    ).toBeNull();
    expect(
      screen.queryByLabelText('Valor inicial do campo Valor aprovado'),
    ).toBeNull();
    expect(screen.queryByText(/Mostrar/)).toBeNull();
  });

  it('mostra junto do tipo o problema do que um script não devolve', () => {
    const message = 'Total: o resultado "Quantidades" precisa ser texto.';

    renderSettings({
      field: quantities,
      kind: 'script-task',
      issues: [
        issueOf({ key: `script-result-type:items:${STEP_ID}`, message }),
      ],
    });

    expect(screen.getByText(message)).toBeTruthy();
  });
});
