import {
  fixedPriorityOf,
  fromTextLiteral,
  toTextLiteral,
} from './task-brief-expressions';

describe('toTextLiteral e fromTextLiteral', () => {
  it.each([
    ['texto simples', 'Revisar o pedido', "'Revisar o pedido'"],
    ['aspas simples', "Caixa d'água", String.raw`'Caixa d\'água'`],
    ['aspas duplas', 'Pedido "urgente"', `'Pedido "urgente"'`],
    ['barra invertida', String.raw`C:\notas`, String.raw`'C:\\notas'`],
    ['barra no fim', 'pasta\\', String.raw`'pasta\\'`],
    ['quebra de linha', 'Linha 1\nLinha 2', String.raw`'Linha 1\nLinha 2'`],
    [
      'retorno de carro',
      'Linha 1\r\nLinha 2',
      String.raw`'Linha 1\r\nLinha 2'`,
    ],
    ['barra antes de aspas', String.raw`\'`, String.raw`'\\\''`],
    ['texto vazio', '', "''"],
  ])('grava e lê de volta: %s', (_name, text, expression) => {
    expect(toTextLiteral(text)).toBe(expression);
    expect(fromTextLiteral(expression)).toBe(text);
  });

  it('lê o texto com espaços em volta das aspas', () => {
    expect(fromTextLiteral("  'Revisar' ")).toBe('Revisar');
  });

  it.each([
    ['uma soma de textos', "'a' + 'b'"],
    ['um caminho dos dados', 'etapas.pedido.item'],
    ['as aspas que não fecham', String.raw`'abc\'`],
    ['um escape que a tela não escreve', String.raw`'\u00e1'`],
    ['a quebra de linha crua', "'a\nb'"],
    ['as aspas duplas', '"Revisar"'],
    ['uma aspa só', "'"],
    ['a expressão vazia', ''],
  ])('deixa como expressão: %s', (_name, expression) => {
    expect(fromTextLiteral(expression)).toBeUndefined();
  });
});

describe('fixedPriorityOf', () => {
  it.each([
    ['0', 0],
    [' 3 ', 3],
    ['10', 10],
  ])('reconhece o nível %s', (expression, priority) => {
    expect(fixedPriorityOf(expression)).toBe(priority);
  });

  it.each(['', '11', '-1', '03', '3.0', 'etapas.pedido.valor > 10 ? 1 : 5'])(
    'deixa "%s" como expressão',
    (expression) => {
      expect(fixedPriorityOf(expression)).toBeUndefined();
    },
  );
});
