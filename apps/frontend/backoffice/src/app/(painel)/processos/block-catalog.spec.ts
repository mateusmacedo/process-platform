import type { NodeType } from '@/shared/api/process-contract';

import { LOCAL_BLOCK_CATALOG, specsOfNodeTypes } from './block-catalog';
import { BLOCK_SPECS } from './model/block-specs';

function type(overrides: Partial<NodeType> & Pick<NodeType, 'kind'>): NodeType {
  return {
    inputLimit: null,
    outputMode: 'single',
    ports: [],
    fields: [],
    eventDefinitionTypes: [],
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

  it('toma do serviço quantas ligações saem de um bloco', () => {
    const specs = specsOfNodeTypes([
      type({ kind: 'start', outputLimit: 1 }),
      type({ kind: 'task', outputLimit: null }),
    ]);

    expect(specs.map((spec) => [spec.kind, spec.outputLimit])).toEqual([
      ['start', undefined],
      ['task', 'many'],
    ]);
  });

  it('sem o limite de saída no serviço, vale o do painel', () => {
    const specs = specsOfNodeTypes([
      type({ kind: 'start' }),
      type({ kind: 'task' }),
      type({ kind: 'event-gateway' }),
    ]);

    expect(specs.map((spec) => [spec.kind, spec.outputLimit])).toEqual([
      ['start', 'many'],
      ['task', undefined],
      ['event-gateway', 'many'],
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

  it('lê do serviço os eventos que o bloco lança', () => {
    const [end] = specsOfNodeTypes([
      type({
        kind: 'end',
        fields: [
          { name: 'eventInputs', type: 'event-inputs', required: false },
        ],
        eventDefinitionTypes: ['signal', 'error'],
      }),
    ]);

    expect(end?.event).toEqual({ role: 'throw', types: ['error', 'signal'] });
  });

  it('lê do serviço os eventos que o bloco captura', () => {
    const [wait] = specsOfNodeTypes([
      type({
        kind: 'wait-event',
        fields: [
          { name: 'eventOutputs', type: 'event-outputs', required: false },
        ],
        eventDefinitionTypes: ['message', 'signal'],
      }),
    ]);

    expect(wait?.event).toEqual({
      role: 'catch',
      types: ['signal', 'message'],
    });
  });

  it('trata como captura o bloco que só espera o tempo, que não traz dado', () => {
    const [timer] = specsOfNodeTypes([
      type({ kind: 'timer', eventDefinitionTypes: ['timer'] }),
    ]);

    expect(timer?.event).toEqual({ role: 'catch', types: ['timer'] });
  });

  it.each([
    ['não tem os dados do evento', [], ['signal']],
    ['não aceita definição nenhuma', ['eventInputs'], []],
    ['só aceita um tipo que o painel não conhece', ['eventInputs'], ['novo']],
  ])('não oferece eventos no bloco que %s', (_, names, types) => {
    const [end] = specsOfNodeTypes([
      type({
        kind: 'end',
        fields: names.map((name) => ({ name, type: name, required: false })),
        eventDefinitionTypes: types,
      }),
    ]);

    expect(end?.event).toBeUndefined();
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
