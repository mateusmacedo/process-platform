import { screen, within } from '@testing-library/react';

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

    expect(section('Resultados do fim')).not.toBeNull();
  });

  it('oferece na borda os cinco gatilhos', () => {
    open({ type: 'exception', data: { exceptionTrigger: 'error' } });
    const captured = section('Eventos capturados') as HTMLElement;

    expect(
      within(captured)
        .getAllByRole('button')
        .map((button) => button.textContent),
    ).toEqual([
      'Adicionar erro',
      'Adicionar escalação',
      'Adicionar sinal',
      'Adicionar mensagem',
      'Adicionar tempo',
    ]);
  });
});
