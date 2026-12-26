import { newField } from '../model/structure-field-edits';
import {
  addingRefusal,
  innerTexts,
  lossQuestion,
  optionsRefusal,
  shownPath,
} from './structure-texts';

describe('addingRefusal', () => {
  it('deixa acrescentar enquanto cabe', () => {
    expect(addingRefusal({ level: 5, count: 29, total: 199 })).toBeUndefined();
  });

  it.each([
    ['o nível', { level: 6, count: 0, total: 5 }, /até 5 níveis/],
    ['o grupo', { level: 1, count: 30, total: 30 }, /até 30 campos/],
    ['a estrutura', { level: 2, count: 1, total: 200 }, /até 200 campos/],
  ])('diz por que não cabe com %s no limite', (_what, params, reason) => {
    expect(addingRefusal(params)).toMatch(reason);
  });
});

describe('optionsRefusal', () => {
  it('aceita até 50 opções de até 80 caracteres', () => {
    const options = Array.from({ length: 50 }, (_, index) =>
      `${index}`.padEnd(80, 'x'),
    );

    expect(optionsRefusal(options)).toBeUndefined();
  });

  it('recusa a lista vazia, a longa demais e a opção longa demais', () => {
    const many = Array.from({ length: 51 }, (_, index) => `op ${index}`);

    expect(optionsRefusal([])).toBe('Informe ao menos uma opção.');
    expect(optionsRefusal(many)).toBe('Use até 50 opções.');
    expect(optionsRefusal(['x'.repeat(81)])).toBe(
      'Cada opção tem até 80 caracteres.',
    );
  });
});

describe('textos com o caminho', () => {
  it('diz o caminho do campo, inclusive o do que não tem nome', () => {
    const named = newField('rua');
    const unnamed = newField('');

    expect(shownPath({ field: named, path: 'endereco.rua' })).toBe(
      'endereco.rua',
    );
    expect(shownPath({ field: unnamed, path: 'endereco.' })).toBe(
      'endereco.sem nome',
    );
    expect(innerTexts({ field: unnamed, path: '' }).legend).toBe(
      'Campos de sem nome',
    );
  });

  it('conta os campos que a troca de tipo apaga', () => {
    expect(lossQuestion({ path: 'a', count: 1 })).toBe(
      'Trocar o tipo de "a" apaga o campo de dentro.',
    );
    expect(lossQuestion({ path: 'a', count: 3 })).toBe(
      'Trocar o tipo de "a" apaga os 3 campos de dentro.',
    );
  });
});
