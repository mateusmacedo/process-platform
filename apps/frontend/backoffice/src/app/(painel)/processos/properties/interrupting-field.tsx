import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import { useDeclarations } from '../declarations-context';
import { definitionsOf } from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import type { ProcessNode } from '../process-graph';
import { blockIssue } from './expression-input';
import type { Update } from './field-controls';

const ERROR_ALWAYS_INTERRUPTS =
  'A captura de um erro sempre interrompe a atividade.';

const PATH_REJOINS = ['boundary-path-rejoins'];

export interface InterruptingFieldProps {
  readonly node: ProcessNode;
  readonly issues: readonly ProcessIssue[];
  readonly update: Update;
}

/**
 * Se o evento de borda interrompe a atividade ou abre um caminho a mais ao lado dela. A captura de erro trava a escolha,
 * e a volta do caminho a mais ao fluxo da atividade aparece aqui, porque é esta escolha que a provoca.
 */
export function InterruptingField({
  node,
  issues,
  update,
}: Readonly<InterruptingFieldProps>) {
  const id = useId();
  const noteId = useId();
  const declarations = useDeclarations();
  const interrupting = node.data.interrupting !== false;
  const capturesError = definitionsOf(node.data, declarations).some(
    (definition) => definition.type === 'error',
  );
  const locked = interrupting && capturesError;
  const rejoins = blockIssue({ issues, codes: PATH_REJOINS, nodeId: node.id });
  const note = locked ? ERROR_ALWAYS_INTERRUPTS : rejoins?.message;
  return (
    <div className="mb-3">
      <CheckField
        id={id}
        label="Interrompe a atividade (sem marcar, abre um caminho a mais)"
        checked={interrupting}
        disabled={locked}
        describedBy={note === undefined ? undefined : noteId}
        onChange={(checked) => update({ interrupting: checked })}
      />
      {note === undefined ? null : (
        <div id={noteId} className="form-text">
          {note}
        </div>
      )}
    </div>
  );
}
