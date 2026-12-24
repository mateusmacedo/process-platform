import { screen } from '@testing-library/react';

import type { BlockData, Graph } from '../model/blocks';
import { renderBlock } from './block-properties-test-kit';

interface BoundaryGraphParams {
  readonly type: string;
  readonly data?: Partial<BlockData>;
}

function graphWith({ type, data }: BoundaryGraphParams): Graph {
  return {
    nodes: [
      {
        id: 'ev',
        type,
        position: { x: 0, y: 0 },
        data: { label: 'Evento', ...data },
      },
    ],
    edges: [],
  };
}

function open(params: BoundaryGraphParams) {
  renderBlock({ graph: graphWith(params), nodeId: 'ev' });
}

const section = (name: string) => screen.queryByRole('region', { name });

describe('BlockProperties: eventos de erro', () => {
  it('oferece o lançamento no fim', () => {
    open({ type: 'end' });

    expect(section('Eventos lançados')).not.toBeNull();
  });

  it('não oferece a captura na borda de prazo sem erros', () => {
    open({ type: 'exception', data: { exceptionTrigger: 'timeout' } });

    expect(section('Eventos capturados')).toBeNull();
  });

  it('mostra os erros que sobraram na borda de prazo, para remover', () => {
    open({
      type: 'exception',
      data: {
        exceptionTrigger: 'timeout',
        eventDefinitions: [{ id: 'd-1', type: 'error' }],
      },
    });

    expect(section('Eventos capturados')).not.toBeNull();
  });
});
