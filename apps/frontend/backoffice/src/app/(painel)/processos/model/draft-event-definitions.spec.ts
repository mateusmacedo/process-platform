import {
  readDefinitionRefs,
  readEventDefinitions,
  readEventInputs,
  readEventOutputs,
} from './draft-event-definitions';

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
