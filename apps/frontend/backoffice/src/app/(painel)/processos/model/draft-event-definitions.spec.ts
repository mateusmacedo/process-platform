import {
  readDefinitionRefs,
  readEventDefinitions,
  readEventInputs,
  readEventOutputs,
} from './draft-event-definitions';

describe('leitura da definição de tempo', () => {
  it('lê os três tempos e o fuso como estão, literais ou expressões', () => {
    const definitions = [
      { id: 'a', type: 'timer', timeDate: '2027-01-31T18:00:00Z' },
      { id: 'b', type: 'timer', timeDuration: 'etapas.pedido.prazo' },
      { id: 'c', type: 'timer', timeCycle: 'R3/PT1H' },
      { id: 'd', type: 'timer' },
      {
        id: 'e',
        type: 'timer',
        timeCycle: 'R/2027-01-31T09:00/P1D',
        timeZone: 'America/Sao_Paulo',
      },
    ];

    expect(readEventDefinitions(definitions)).toEqual({
      value: definitions,
      adjusted: false,
    });
  });

  it('descarta o tempo que não é texto e a definição sem id, e avisa', () => {
    expect(
      readEventDefinitions([
        { id: 'a', type: 'timer', timeDuration: 2 },
        { type: 'timer', timeDuration: 'P2D' },
      ]),
    ).toEqual({ value: [{ id: 'a', type: 'timer' }], adjusted: true });
  });
});

describe('leitura do término', () => {
  it('lê o término com a documentação dele e nada além dela', () => {
    const documented = {
      id: 'b',
      type: 'terminate',
      documentation: [{ text: 'Pedido recusado encerra tudo' }],
    };

    expect(
      readEventDefinitions([
        { id: 'a', type: 'terminate', signalRef: 's' },
        documented,
      ]),
    ).toEqual({
      value: [{ id: 'a', type: 'terminate' }, documented],
      adjusted: false,
    });
  });

  it('descarta o término sem id, e avisa', () => {
    expect(readEventDefinitions([{ type: 'terminate' }])).toEqual({
      value: undefined,
      adjusted: true,
    });
  });
});

describe('leitura dos campos de evento do bloco', () => {
  it('lê definições, referências, cargas e capturas', () => {
    const definitions = readEventDefinitions([
      { id: 'd', type: 'error', errorRef: 'e' },
    ]);
    const refs = readDefinitionRefs(['r', '']);
    const inputs = readEventInputs([
      {
        definitionId: 'd',
        mappings: [
          { id: 'm', key: 'motivo', expression: '1' },
          { id: 'n', key: 'x' },
          { key: 'sem id' },
        ],
      },
      { mappings: [] },
    ]);
    const outputs = readEventOutputs([{ definitionId: 'd', key: 'k' }, {}]);

    expect(definitions).toEqual({
      value: [{ id: 'd', type: 'error', errorRef: 'e' }],
      adjusted: false,
    });
    expect(refs).toEqual({ value: ['r'], adjusted: true });
    expect(inputs.value).toEqual([
      {
        definitionId: 'd',
        mappings: [{ id: 'm', key: 'motivo', expression: '1' }],
      },
    ]);
    expect(inputs.adjusted).toBe(true);
    expect(outputs).toEqual({
      value: [{ definitionId: 'd', key: 'k' }],
      adjusted: true,
    });
  });

  it('não dá valor para o campo ausente ou vazio', () => {
    expect(readEventDefinitions(undefined)).toEqual({
      value: undefined,
      adjusted: false,
    });
    expect(readDefinitionRefs([])).toEqual({
      value: undefined,
      adjusted: false,
    });
  });
});
