import { screen } from '@testing-library/react';

import type { StepRepetition } from '../model/repetition';
import { mockReactFlow } from '../react-flow-test-setup';
import { partOf, renderNode } from './node-test-kit';

mockReactFlow();

const VERTICAL = 'M2 1V9 M5 1V9 M8 1V9';
const HORIZONTAL = 'M1 2H9 M1 5H9 M1 8H9';
const MARKERS = '.process-activity__markers';

function repeating(mode: StepRepetition['mode']): StepRepetition {
  return { mode, source: { kind: 'candidates' } };
}

describe('o marcador da etapa que se repete', () => {
  it.each([
    ['human-task', 'parallel', VERTICAL, 'ao mesmo tempo'],
    ['approval', 'parallel', VERTICAL, 'ao mesmo tempo'],
    ['human-task', 'sequential', HORIZONTAL, 'uma de cada vez'],
    ['approval', 'sequential', HORIZONTAL, 'uma de cada vez'],
  ] as const)(
    'põe na base de %s, no modo %s, as três linhas com o nome dele',
    (type, mode, lines, words) => {
      const { container } = renderNode({
        type,
        data: { repetition: repeating(mode) },
      });

      const path = partOf(container, `${MARKERS} svg path`);
      expect(path.getAttribute('d')).toBe(lines);
      expect(screen.getByText(`Etapa que se repete, ${words}`)).toBeTruthy();
      expect(partOf(container, '.process-activity--repeated')).toBeTruthy();
    },
  );

  it('mantém o tipo no canto junto do marcador da base', () => {
    const { container } = renderNode({
      type: 'human-task',
      data: { repetition: repeating('parallel') },
    });

    expect(
      partOf(container, '.process-activity__type > .process-marker--user'),
    ).toBeTruthy();
  });

  it('não marca a etapa que abre uma tarefa só', () => {
    const { container } = renderNode({ type: 'approval' });

    expect(container.querySelector(MARKERS)).toBeNull();
    expect(container.querySelector('.process-activity--repeated')).toBeNull();
  });
});
