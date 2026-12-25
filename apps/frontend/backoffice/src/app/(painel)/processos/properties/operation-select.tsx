import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type { Declarations } from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import {
  type OfferedOperation,
  offeredOperations,
  operationLabel,
} from '../model/offered-operations';
import type { OperationInForce } from '../model/operation-in-force';

/** Os problemas que a validação do `process` prende à própria escolha da operação. */
export const OPERATION_CODES = [
  'unknown-operation',
  'operation-not-message',
  'operation-not-callable',
  'operation-activity-mismatch',
  'operation-message-mismatch',
];

export interface OperationSelectProps {
  readonly label: string;
  readonly declarations: Declarations;
  /** As operações das atividades que o bloco aceita; quem só troca mensagem não tem nenhuma. */
  readonly catalog?: readonly OfferedOperation[];
  readonly activityName?: (activityType: string) => string | undefined;
  readonly messageRef: string | undefined;
  /** A operação que vale agora, escolhida ou não; nenhuma quando falta a mensagem e a atividade. */
  readonly inForce: OperationInForce | undefined;
  /** O que dizer quando nenhuma operação vale ainda. */
  readonly emptyHint: string;
  /** O que a operação escolhida muda no bloco. */
  readonly chosenHint?: string;
  readonly issue?: ProcessIssue;
  readonly size?: 'sm';
  readonly disabled?: boolean;
  readonly onChoose: (operationRef: string | undefined) => void;
}

/** A operação de serviço, agrupada por interface; sem escolha, o texto abaixo diz qual vale. */
export function OperationSelect({
  label,
  declarations,
  catalog,
  activityName,
  messageRef,
  inForce,
  emptyHint,
  chosenHint,
  issue,
  size,
  disabled,
  onChoose,
}: Readonly<OperationSelectProps>) {
  const id = useId();
  const hintId = useId();
  const issueId = useId();
  const groups = offeredOperations({ declarations, catalog, messageRef });
  const value = inForce?.chosen ? inForce.operationRef : '';
  const stray =
    value !== '' &&
    groups.every(({ operations }) => operations.every((o) => o.id !== value));
  const name =
    inForce &&
    operationLabel({
      operationRef: inForce.operationRef,
      declarations,
      activityName,
    });
  const embeddedHint = name ? `Sem escolha, vale ${name}.` : emptyHint;
  const hint = inForce?.chosen ? name && chosenHint : embeddedHint;
  const describedBy = [hint && hintId, issue && issueId].filter(Boolean);
  const invalid = issue?.severity === 'error';
  return (
    <div className={size === 'sm' ? 'mt-2' : 'mb-3'}>
      <CFormSelect
        id={id}
        label={label}
        size={size}
        disabled={disabled}
        aria-describedby={describedBy.join(' ') || undefined}
        aria-invalid={invalid ? true : undefined}
        invalid={invalid}
        value={value}
        onChange={(event) => onChoose(event.target.value || undefined)}
      >
        <option value="">Sem escolha</option>
        {groups.map((group) => (
          <optgroup key={group.id} label={group.name}>
            {group.operations.map((operation) => (
              <option key={operation.id} value={operation.id}>
                {operation.name}
              </option>
            ))}
          </optgroup>
        ))}
        {stray ? (
          <option value={value}>{name ?? 'Operação que não existe'}</option>
        ) : null}
      </CFormSelect>
      {hint ? (
        <div id={hintId} className="form-text">
          {hint}
        </div>
      ) : null}
      {issue ? (
        <div
          id={issueId}
          className={invalid ? 'invalid-feedback d-block' : 'form-text'}
        >
          {issue.message}
        </div>
      ) : null}
    </div>
  );
}
