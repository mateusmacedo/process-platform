import { instanceData } from './instance-data';

function names(source: 'list' | 'count' | 'candidates'): string[] {
  return instanceData(source).map(({ reference }) => reference);
}

const COUNTS = [
  'repeticao.numero',
  'repeticao.total',
  'repeticao.criadas',
  'repeticao.ativas',
  'repeticao.concluidas',
  'repeticao.terminadas',
];

describe('dados de cada instância', () => {
  it('oferece o item só a quem se repete por item de uma lista', () => {
    expect(names('list')).toEqual(['repeticao.item', ...COUNTS]);
    expect(names('count')).toEqual(COUNTS);
    expect(names('candidates')).toEqual(COUNTS);
  });
});
