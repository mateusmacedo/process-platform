import { fireEvent, screen } from '@testing-library/react';

import { block, link } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

const PROBLEM =
  'O máximo de passagens precisa ser um número inteiro de 1 a 100.';
const CYCLE_NOTE = /A execução aceita 100 voltas/;

function loopGraph(maxPasses?: number) {
  return {
    nodes: [
      block({ id: 'fix', type: 'human-task', data: { label: 'Corrigir' } }),
      block({ id: 'again', type: 'loop', data: { label: 'Laço', maxPasses } }),
    ],
    edges: [
      link({ source: 'fix', target: 'again' }),
      link({ source: 'again', target: 'fix', sourceHandle: 'next' }),
    ],
  };
}

describe('BlockProperties: Laço', () => {
  it('mostra o máximo de passagens e grava o número digitado', () => {
    const commands = renderBlock({ graph: loopGraph(3), nodeId: 'again' });
    const passes = screen.getByLabelText<HTMLInputElement>(
      'Máximo de passagens',
    );

    expect(passes.value).toBe('3');
    expect(passes.type).toBe('number');
    expect(screen.queryByText(PROBLEM)).toBeNull();
    fireEvent.change(passes, { target: { value: '5' } });
    fireEvent.change(passes, { target: { value: '' } });

    expect(commands.updateBlock).toHaveBeenNthCalledWith(1, {
      nodeId: 'again',
      patch: { maxPasses: 5 },
    });
    expect(commands.updateBlock).toHaveBeenNthCalledWith(2, {
      nodeId: 'again',
      patch: { maxPasses: undefined },
    });
  });

  it('avisa no campo o máximo fora de 1 a 100 ou que não é inteiro', () => {
    renderBlock({ graph: loopGraph(150), nodeId: 'again' });

    expect(screen.getByText(PROBLEM)).toBeTruthy();
  });

  it('avisa no campo o Laço sem máximo e mostra o problema da validação do processo', () => {
    const message =
      'Laço: o máximo de passagens precisa ser um número inteiro de 1 a 100.';
    renderBlock({
      graph: loopGraph(),
      nodeId: 'again',
      issues: [
        {
          key: 'invalid-max-passes:again',
          message,
          severity: 'error',
          nodeId: 'again',
        },
      ],
    });

    expect(screen.getByText(PROBLEM)).toBeTruthy();
    expect(screen.getAllByText(message).length).toBeGreaterThan(0);
  });
});

describe('BlockProperties: ciclo sem Laço', () => {
  function backTo(through: 'merge' | 'loop') {
    return {
      nodes: [
        block({ id: 'back', type: 'merge', data: { label: 'Voltar' } }),
        block({ id: 'fix', type: 'human-task', data: { label: 'Corrigir' } }),
        block({ id: 'again', type: through }),
      ],
      edges: [
        link({ source: 'back', target: 'fix' }),
        link({ source: 'fix', target: 'again' }),
        link({ source: 'again', target: 'back' }),
      ],
    };
  }

  it('diz na Convergência quantas voltas a execução aceita', () => {
    renderBlock({ graph: backTo('merge'), nodeId: 'back' });

    expect(screen.getByText(CYCLE_NOTE)).toBeTruthy();
  });

  it('não diz nada quando a volta passa por um Laço', () => {
    renderBlock({ graph: backTo('loop'), nodeId: 'back' });

    expect(screen.queryByText(CYCLE_NOTE)).toBeNull();
  });
});
