import { occurrenceLines } from './binding-occurrence-text';

function refusedFor(code: string): string {
  const [line = ''] = occurrenceLines({
    waiting: 0,
    refused: [{ code, count: 1, lastAt: '' }],
  });
  return line;
}

describe('eventos que não viraram cartão', () => {
  it('não diz nada sem ocorrências', () => {
    expect(occurrenceLines(undefined)).toEqual([]);
  });

  it('conta os que esperam vaga', () => {
    expect(occurrenceLines({ waiting: 1, refused: [] })).toEqual([
      '1 evento espera uma vaga na coluna para virar cartão.',
    ]);
    expect(occurrenceLines({ waiting: 3, refused: [] })).toEqual([
      '3 eventos esperam uma vaga na coluna para virar cartão.',
    ]);
  });

  it.each([
    ['binding_removed', 'o vínculo saiu do quadro'],
    ['binding_version_replaced', 'outra versão do vínculo entrou em uso'],
    ['start_not_in_binding', 'não espera esse Início'],
    ['automation_chain_limit', 'além de 5 vezes seguidas'],
    ['column_removed', 'nasceria saiu do quadro'],
    ['column_locked', 'nasceria está travada'],
    ['novo_motivo', '(novo_motivo)'],
  ])('diz o motivo de %s', (code, reason) => {
    expect(refusedFor(code)).toContain(reason);
  });

  it('diz quantas vezes e quando foi a última', () => {
    const [line] = occurrenceLines({
      waiting: 0,
      refused: [
        {
          code: 'column_locked',
          count: 2,
          lastAt: '2026-12-26T14:05:32Z',
        },
      ],
    });

    expect(line).toMatch(
      /^2 eventos não viraram cartão: .+ está travada\. Última vez: 26\/12\/2026/,
    );
  });
});
