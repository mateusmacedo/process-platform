import { PURCHASE_DATA } from './task-brief-test-kit';
import { toTaskProcessData } from './task-process-data-contract';

const FIELD = { id: 'f1', label: 'Item', type: 'text', value: 'Notebook' };

function readField(field: unknown) {
  return toTaskProcessData({ inputs: [field] })?.inputs.at(0);
}

describe('toTaskProcessData', () => {
  it('lê as etapas com os campos de cada tipo, na ordem do serviço', () => {
    expect(toTaskProcessData(PURCHASE_DATA)).toEqual(PURCHASE_DATA);
  });

  it.each([
    ['ausentes', undefined],
    ['nulos', null],
    ['fora do formato', 'dados'],
  ])('lê como tarefa sem dados os dados %s', (_name, value) => {
    expect(toTaskProcessData(value)).toBeUndefined();
  });

  it('guarda a contagem do que ficou de fora mesmo sem nenhum campo', () => {
    expect(
      toTaskProcessData({ inputs: [], steps: [], omittedFields: 12 }),
    ).toEqual({ inputs: [], steps: [], omittedFields: 12 });
  });

  it('lê como nada cortado a contagem que não é um número inteiro', () => {
    expect(toTaskProcessData({ omittedFields: -1 })).toEqual({
      inputs: [],
      steps: [],
      omittedFields: 0,
    });
  });

  it('deixa de fora a etapa e o campo ilegíveis, sem perder os outros', () => {
    const data = toTaskProcessData({
      steps: [
        'pedido',
        { name: 'Sem endereço', fields: [FIELD] },
        { step: 'pedido', fields: [FIELD, 'campo', { label: 'Sem id' }] },
      ],
    });

    expect(data?.steps).toEqual([
      { step: 'pedido', name: 'pedido', fields: [FIELD] },
    ]);
  });

  it('usa o id no lugar do rótulo que falta e lê o tipo desconhecido como texto', () => {
    expect(readField({ id: 'f9', type: 'mapa', value: true })).toEqual({
      id: 'f9',
      label: 'f9',
      type: 'text',
      value: true,
    });
  });

  it('deixa de fora o campo com um valor que a tela não sabe mostrar', () => {
    expect(readField({ ...FIELD, value: { nome: 'Ana' } })).toBeUndefined();
    expect(readField({ ...FIELD, value: null })).toBeUndefined();
  });

  it('mantém a posição do item sem valor no resultado do "para cada"', () => {
    const field = { ...FIELD, type: 'checkbox', value: [true, null, false] };

    expect(readField(field)?.value).toEqual([true, null, false]);
  });

  it('lê as linhas do grupo sem as células nulas e sem as linhas vazias', () => {
    const field = readField({
      id: 'g',
      label: 'Sócios',
      type: 'group',
      fields: [{ id: 's1', type: 'mapa' }, { label: 'Sem id' }, 'subcampo'],
      value: [{ s1: 'Ana', s2: null }, { s1: null }, 'linha'],
    });

    expect(field?.fields).toEqual([{ id: 's1', label: 's1', type: 'text' }]);
    expect(field?.value).toEqual([{ s1: 'Ana' }]);
  });

  it('lê como grupo vazio o que não tem nenhuma linha com valor', () => {
    expect(readField({ id: 'g', type: 'group', value: [{}] })?.value).toEqual(
      [],
    );
  });
});
