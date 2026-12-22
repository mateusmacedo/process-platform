import type { NodeType } from '@/shared/api/process-contract';

import { LOCAL_BLOCK_CATALOG, specsOfNodeTypes } from './block-catalog';
import { BLOCK_SPECS } from './model/block-specs';

function type(overrides: Partial<NodeType> & Pick<NodeType, 'kind'>): NodeType {
  return {
    inputLimit: null,
    outputMode: 'single',
    ports: [],
    fields: [],
    ...overrides,
  };
}

describe('specsOfNodeTypes', () => {
  it('oferece só os tipos que o serviço tem, na ordem da biblioteca e com o texto do painel', () => {
    const specs = specsOfNodeTypes([
      type({ kind: 'end', outputMode: 'none' }),
      type({ kind: 'start', inputLimit: 0 }),
      type({ kind: 'task' }),
    ]);

    expect(specs.map((spec) => spec.kind)).toEqual(['start', 'end', 'task']);
    expect(specs[0]).toMatchObject({
      label: 'Início',
      category: 'events',
      hint: 'Ponto de partida do processo.',
    });
  });

  it('toma do serviço o limite de entrada e o modo de saída', () => {
    const specs = specsOfNodeTypes([
      type({ kind: 'start', inputLimit: 0, outputMode: 'single' }),
      type({ kind: 'task', inputLimit: 1, outputMode: 'branches' }),
      type({ kind: 'end', inputLimit: null, outputMode: 'none' }),
    ]);

    expect(specs.map((spec) => [spec.kind, spec.input, spec.output])).toEqual([
      ['start', 'none', 'single'],
      ['end', 'many', 'none'],
      ['task', 'one', 'branches'],
    ]);
  });

  it('aceita o Laço com a entrada sem limite e o modo de saída das passagens', () => {
    const [loop] = specsOfNodeTypes([
      type({ kind: 'loop', inputLimit: null, outputMode: 'passes' }),
    ]);

    expect(loop).toMatchObject({
      kind: 'loop',
      input: 'many',
      output: 'passes',
    });
  });

  it('mantém o modo de saída do painel quando o serviço manda um modo desconhecido', () => {
    const [task] = specsOfNodeTypes([
      type({ kind: 'task', outputMode: 'novo' }),
    ]);

    expect(task?.output).toBe('single');
  });

  it('ignora o tipo que o painel não sabe desenhar', () => {
    expect(specsOfNodeTypes([type({ kind: 'conector-novo' })])).toEqual([]);
  });

  it('não oferece nada quando o serviço devolve um catálogo vazio', () => {
    expect(specsOfNodeTypes([])).toEqual([]);
  });
});

describe('LOCAL_BLOCK_CATALOG', () => {
  it('é a biblioteca que o painel conhece', () => {
    expect(LOCAL_BLOCK_CATALOG).toEqual({ kind: 'ready', specs: BLOCK_SPECS });
  });
});
