import type { CardFieldDefinition } from '../model/card-field-types';
import {
  FIELD_FORMATS,
  fieldNameOf,
  formatName,
  formOf,
  movedField,
  placeRefusal,
  withField,
} from './card-field-drafts';

const NUMBER: CardFieldDefinition = {
  name: 'valor',
  title: 'Valor',
  type: 'number',
  defaultValue: 12.5,
  required: true,
};
const CHOICE: CardFieldDefinition = {
  name: 'estado',
  title: 'Estado',
  type: 'string',
  options: ['Aberto', 'Fechado'],
  defaultValue: 'Aberto',
  required: false,
};
const FLAG: CardFieldDefinition = {
  name: 'urgente',
  title: 'Urgente',
  type: 'boolean',
  defaultValue: false,
  required: false,
};
const DATE: CardFieldDefinition = {
  name: 'entrega',
  title: 'Entrega',
  type: 'string',
  date: true,
  required: false,
};

describe('FIELD_FORMATS', () => {
  it('oferece os formatos do recorte na ordem da tela', () => {
    expect(FIELD_FORMATS.map((option) => option.name)).toEqual([
      'Texto',
      'Número decimal',
      'Data',
      'Sim ou não',
      'Lista de opções',
    ]);
  });
});

describe('formatName', () => {
  it('dá o nome do formato de cada campo', () => {
    expect(
      [NUMBER, CHOICE, FLAG, DATE].map((field) => formatName(field)),
    ).toEqual(['Número decimal', 'Lista de opções', 'Sim ou não', 'Data']);
  });
});

describe('formOf', () => {
  it('põe o campo no formulário, com as opções uma por linha e o valor inicial como texto', () => {
    expect(formOf(CHOICE)).toEqual({
      title: 'Estado',
      format: 'options',
      options: 'Aberto\nFechado',
      defaultValue: 'Aberto',
      required: false,
    });
    expect(formOf(NUMBER).defaultValue).toBe('12.5');
    expect(formOf(FLAG).defaultValue).toBe('false');
    expect(formOf(DATE)).toMatchObject({ format: 'date', defaultValue: '' });
  });
});

describe('fieldNameOf', () => {
  it('tira o nome do rótulo, sem acentos, começando por letra e sem repetir', () => {
    const taken = new Set(['situacao']);

    expect(fieldNameOf({ title: 'Situação', taken })).toBe('situacao_2');
    expect(fieldNameOf({ title: '2ª via', taken })).toBe('dado_2_via');
  });
});

describe('movedField', () => {
  it('devolve a mesma ordem quando o campo não existe', () => {
    expect(
      movedField({ fields: [NUMBER, CHOICE], name: 'outro', offset: 1 }),
    ).toEqual([NUMBER, CHOICE]);
  });
});

describe('withField', () => {
  it('troca o campo de mesmo nome no lugar dele', () => {
    const renamed = { ...NUMBER, title: 'Valor total' };

    expect(withField({ fields: [NUMBER, CHOICE], field: renamed })).toEqual([
      renamed,
      CHOICE,
    ]);
  });
});

describe('placeRefusal', () => {
  it('acha o campo e a parte pelo caminho do esquema', () => {
    expect(
      placeRefusal({ name: 'properties.valor.default', message: 'Não serve.' }),
    ).toEqual({ name: 'valor', part: 'defaultValue', message: 'Não serve.' });
  });

  it('sem parte conhecida, fica só o campo; fora de properties, só o motivo', () => {
    expect(
      placeRefusal({ name: 'properties.valor', message: 'Nome ruim.' }),
    ).toEqual({ name: 'valor', part: undefined, message: 'Nome ruim.' });
    expect(
      placeRefusal({ name: 'properties.valor.minimum', message: 'Fora.' }),
    ).toEqual({ name: 'valor', part: undefined, message: 'Fora.' });
    expect(placeRefusal({ name: 'required', message: 'Lista.' })).toEqual({
      message: 'Lista.',
    });
    expect(placeRefusal({ name: 'properties', message: 'Demais.' })).toEqual({
      message: 'Demais.',
    });
  });
});
