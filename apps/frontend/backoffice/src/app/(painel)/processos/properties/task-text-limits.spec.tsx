import { fireEvent, screen } from '@testing-library/react';

import type { BlockData, BlockKind } from '../model/blocks';
import type { ProcessIssue } from '../model/issues';
import { block } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

const INSTRUCTIONS = 'Instruções';
const EXPECTED_RESULT = 'Resultado esperado';
const UNDO = 'Como desfazer esta etapa se o processo for cancelado';
const INSTRUCTIONS_PROBLEM =
  'Conferir: as instruções passam de 5000 caracteres.';
const RESULT_PROBLEM =
  'Conferir: o resultado esperado passa de 1000 caracteres.';
const UNDO_PROBLEM = 'Conferir: o que desfazer passa de 500 caracteres.';

const TOO_LONG_INSTRUCTIONS: ProcessIssue = {
  key: 'instructions-too-long:step',
  severity: 'error',
  message: INSTRUCTIONS_PROBLEM,
  nodeId: 'step',
};
const TOO_LONG_RESULT: ProcessIssue = {
  key: 'expected-result-too-long:step',
  severity: 'error',
  message: RESULT_PROBLEM,
  nodeId: 'step',
};

const TOO_LONG_UNDO: ProcessIssue = {
  key: 'compensation-too-long:step',
  severity: 'error',
  message: UNDO_PROBLEM,
  nodeId: 'step',
};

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

/** O que o leitor de tela lê junto do campo: a ajuda e, quando há, o problema. */
function noteOf(field: HTMLElement): string {
  const noteId = field.getAttribute('aria-describedby') ?? '';
  return document.getElementById(noteId)?.textContent ?? '';
}

describe('BlockProperties: limite dos textos longos da etapa', () => {
  it.each(['human-task', 'approval'] as const)(
    'mostra ao lado das instruções da etapa %s que elas passaram do limite',
    (type) => {
      renderStep({ type, issues: [TOO_LONG_INSTRUCTIONS] });

      const field = screen.getByLabelText(INSTRUCTIONS);

      expect(field.getAttribute('aria-invalid')).toBe('true');
      expect(noteOf(field)).toContain(INSTRUCTIONS_PROBLEM);
      expect(noteOf(field)).toContain('Quem recebe a tarefa lê este texto');
    },
  );

  it('mostra o problema do resultado esperado só no campo dele', () => {
    renderStep({ type: 'human-task', issues: [TOO_LONG_RESULT] });

    const result = screen.getByLabelText(EXPECTED_RESULT);
    const instructions = screen.getByLabelText(INSTRUCTIONS);

    expect(result.getAttribute('aria-invalid')).toBe('true');
    expect(noteOf(result)).toContain(RESULT_PROBLEM);
    expect(instructions.getAttribute('aria-invalid')).toBeNull();
    expect(noteOf(instructions)).toBe('');
  });

  it('mostra no texto da compensação que ele passou do limite', () => {
    renderStep({ type: 'human-task', issues: [TOO_LONG_UNDO] });

    const undo = screen.getByLabelText(UNDO);

    expect(undo.getAttribute('aria-invalid')).toBe('true');
    expect(noteOf(undo)).toContain(UNDO_PROBLEM);
    expect(noteOf(undo)).toContain('Diga o que precisa ser desfeito.');
  });

  it.each([
    [INSTRUCTIONS, 'instructions', 5001],
    [EXPECTED_RESULT, 'expectedResult', 1001],
    [UNDO, 'compensation', 501],
  ] as const)(
    'aceita inteiro o texto colado em "%s", mesmo acima do limite',
    (label, field, length) => {
      const pasted = 'a'.repeat(length);
      const commands = renderStep({ type: 'human-task' });
      const input = screen.getByLabelText(label);

      expect(input.hasAttribute('maxlength')).toBe(false);
      fireEvent.change(input, { target: { value: pasted } });

      expect(commands.updateBlock).toHaveBeenCalledWith({
        nodeId: 'step',
        patch: { [field]: pasted },
      });
    },
  );
});
