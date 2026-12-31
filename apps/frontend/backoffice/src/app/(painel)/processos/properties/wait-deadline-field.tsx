import { AssistedRule } from '../assisted-rule/assisted-rule';
import { useDeclarations } from '../declarations-context';
import { FIELD_LABEL } from '../model/conversion';
import { definitionsOf } from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import type { ProcessNode } from '../process-graph';
import { blockIssue } from './expression-input';
import type { Update } from './field-controls';
import { OptionalDuration } from './time-inputs';

const DEADLINE_ISSUES = ['conflicting-deadline'];

export interface WaitDeadlineFieldProps {
  readonly node: ProcessNode;
  readonly issues: readonly ProcessIssue[];
  readonly update: Update;
}

/**
 * O prazo da espera por um evento, com a saída própria dele.
 *
 * WHY: a espera por um tempo não tem prazo, e o campo sai da tela. Num desenho que chega com os dois, ele continua ali,
 * porque é por ele que a pessoa apaga o prazo e resolve o problema.
 */
export function WaitDeadlineField({
  node,
  issues,
  update,
}: Readonly<WaitDeadlineFieldProps>) {
  const declarations = useDeclarations();
  const { deadline } = node.data;
  const timed = definitionsOf(node.data, declarations).some(
    ({ type }) => type === 'timer',
  );
  if (timed && deadline === undefined) {
    return null;
  }
  const issue = blockIssue({
    issues,
    codes: DEADLINE_ISSUES,
    nodeId: node.id,
  });
  return (
    <>
      <OptionalDuration
        toggleLabel="Tem prazo (abre a saída Prazo expirado)"
        label={FIELD_LABEL.deadline}
        value={deadline}
        onChange={(next) => update({ deadline: next })}
      />
      {issue === undefined ? null : (
        <p className="invalid-feedback d-block">{issue.message}</p>
      )}
      <AssistedRule target={{ kind: 'deadline', nodeId: node.id }} />
    </>
  );
}
