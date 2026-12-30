import { subfieldKeys } from '@/shared/process/field-keys';
import type { StepField } from '@/shared/process/fields';

import {
  addSubfield,
  asSubfield,
  moveSubfield,
  patchSubfield,
  removeSubfield,
} from './group-fields';

function text(id: string, label: string, key?: string): StepField {
  const field: StepField = { id, label, type: 'text', required: false };
  return key === undefined ? field : { ...field, key };
}

function keysOf(fields: readonly StepField[]): string[] {
  return [...subfieldKeys(fields).values()];
}

describe('subfieldKeys', () => {
  it('sugere a chave pelo nome, sem reservar os nomes da etapa', () => {
    const fields = [text('a', 'Saída'), text('b', 'Parecer')];

    expect(keysOf(fields)).toEqual(['saida', 'parecer']);
  });

  it('dá um número à chave repetida dentro do grupo', () => {
    const fields = [text('a', 'Nome'), text('b', 'Nome')];

    expect(keysOf(fields)).toEqual(['nome', 'nome_2']);
  });
});

describe('subcampos', () => {
  it('acrescenta um texto curto com nome provisório livre', () => {
    const fields = addSubfield({
      fields: [text('a', 'Campo 1')],
      id: 'b',
    });

    expect(fields.at(1)).toEqual({
      id: 'b',
      label: 'Campo 2',
      type: 'text',
      required: false,
    });
  });

  it('cria as opções ao virar lista de opções e as tira ao deixar de ser', () => {
    const choice = patchSubfield({
      fields: [text('a', 'Tipo')],
      id: 'a',
      patch: { type: 'choice' },
    });
    const number = patchSubfield({
      fields: [{ ...choice[0], options: ['PF'] }],
      id: 'a',
      patch: { type: 'number' },
    });

    expect(choice[0].options).toEqual([]);
    expect(number[0]).not.toHaveProperty('options');
  });

  it('grava a chave escrita e a apaga quando fica vazia', () => {
    const fields = [text('a', 'Nome', 'n')];

    const emptied = patchSubfield({ fields, id: 'a', patch: { key: '' } });

    expect(emptied[0]).not.toHaveProperty('key');
  });

  it('o nome novo que repete a sugestão de outro não toma a chave dele', () => {
    const fields = [text('a', 'Nome'), text('b', 'Documento')];

    const renamed = patchSubfield({
      fields,
      id: 'a',
      patch: { label: 'Documento' },
    });

    expect(keysOf(renamed)).toEqual(['documento_2', 'documento']);
  });

  it('mover mantém a chave de cada subcampo', () => {
    const fields = [text('a', 'Nome'), text('b', 'Nome')];

    const moved = moveSubfield({ fields, id: 'b', toIndex: 0 });

    expect(moved.map(({ id }) => id)).toEqual(['b', 'a']);
    expect(keysOf(moved)).toEqual(['nome_2', 'nome']);
  });

  it('não muda nada ao mover um subcampo que não existe', () => {
    const fields = [text('a', 'Nome')];

    expect(moveSubfield({ fields, id: 'x', toIndex: 0 })).toBe(fields);
  });

  it('remover mantém a chave dos que ficam', () => {
    const fields = [text('a', 'Nome'), text('b', 'Nome')];

    const left = removeSubfield({ fields, id: 'a' });

    expect(keysOf(left)).toEqual(['nome_2']);
  });

  it('só deixa no subcampo o que ele pode ter', () => {
    const read = asSubfield({
      ...text('a', 'Nome', 'n'),
      initial: 'x',
      visibleWhen: 'has(formulario.a)',
      itemType: 'text',
      fields: [],
    });

    expect(read).toEqual({
      ...text('a', 'Nome', 'n'),
      visibleWhen: 'has(formulario.a)',
    });
  });
});
