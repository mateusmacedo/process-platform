import { fireEvent, screen } from '@testing-library/react';

import type { BlockData, BlockKind } from '../model/blocks';
import type { ProcessIssue } from '../model/issues';
import { block } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

const SUBJECT = 'Assunto';
const PRIORITY = 'Prioridade';

interface StepParams {
  readonly type: BlockKind;
  readonly data?: Partial<BlockData>;
  readonly issues?: readonly ProcessIssue[];
}

function renderStep({ type, data = {}, issues }: StepParams) {
  return renderBlock({
    graph: { nodes: [block({ id: 'step', type, data })], edges: [] },
    nodeId: 'step',
    issues,
  });
}

/**
 * O problema ligado ao campo.
 *
 * WHY: o painel repete a mensagem na lista de problemas do bloco, e procurá-la na tela toda acharia as duas.
 */
function problemOf(label: string): string | null | undefined {
  const field = screen.getByLabelText(label);
  const noteId = field.getAttribute('aria-describedby') ?? '';
  return document.getElementById(noteId)?.textContent;
}

describe('BlockProperties: assunto e prioridade da tarefa', () => {
  it.each(['human-task', 'approval'] as const)(
    'grava o assunto e a prioridade da etapa %s',
    (type) => {
      const commands = renderStep({ type });

      fireEvent.change(screen.getByLabelText('Texto do assunto'), {
        target: { value: 'Revisar o pedido' },
      });
      fireEvent.change(screen.getByLabelText(PRIORITY), {
        target: { value: '3' },
      });

      expect(commands.updateBlock).toHaveBeenCalledWith({
        nodeId: 'step',
        patch: { subject: "'Revisar o pedido'" },
      });
      expect(commands.updateBlock).toHaveBeenCalledWith({
        nodeId: 'step',
        patch: { priority: '3' },
      });
    },
  );

  it.each(['task', 'for-each', 'automated-task', 'decision'] as const)(
    'não oferece o assunto nem a prioridade na etapa %s',
    (type) => {
      renderStep({ type });

      expect(screen.queryByLabelText(SUBJECT)).toBeNull();
      expect(screen.queryByLabelText(PRIORITY)).toBeNull();
    },
  );

  it('mostra em cada campo o problema que a validação apontou nele', () => {
    const issues: readonly ProcessIssue[] = [
      {
        key: 'subject-expression:step',
        severity: 'error',
        message: 'O assunto usa um dado que não existe.',
        nodeId: 'step',
      },
      {
        key: 'priority-expression:step',
        severity: 'error',
        message: 'A prioridade usa um dado que não existe.',
        nodeId: 'step',
      },
    ];
    renderStep({
      type: 'human-task',
      data: { subject: 'etapas.x.y', priority: 'etapas.x.z' },
      issues,
    });

    expect(problemOf('Expressão do assunto')).toBe(
      'O assunto usa um dado que não existe.',
    );
    expect(problemOf('Expressão da prioridade')).toBe(
      'A prioridade usa um dado que não existe.',
    );
  });
});
