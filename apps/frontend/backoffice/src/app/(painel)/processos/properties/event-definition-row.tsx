import { cilArrowBottom, cilArrowTop, cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import {
  type ErrorDeclaration,
  type EventDefinition,
  reusableDefinitionLabel,
} from '../model/declarations';
import {
  chooseError,
  moveDefinition,
  removeDefinition,
} from '../model/event-data';
import { applyDefinitionStep, applyStep, type EventBlock } from './event-block';
import { CaptureKey, ThrownPayload } from './event-payload-fields';
import { itemIssue } from './expression-input';
import { NewErrorForm } from './new-error-form';

function errorLabel(error: ErrorDeclaration): string {
  const name = error.name || 'Erro sem nome';
  return error.errorCode ? `${name} (${error.errorCode})` : name;
}

interface DefinitionChoiceProps {
  readonly block: EventBlock;
  readonly definition: EventDefinition;
  readonly label: string;
}

/** O erro da definição contida no bloco, com o atalho para criar um erro novo. */
function DefinitionChoice({
  block,
  definition,
  label,
}: Readonly<DefinitionChoiceProps>) {
  const id = useId();
  const noteId = useId();
  const [creating, setCreating] = useState(false);
  const { node, declarations, role, issues, commands } = block;
  const value = definition.errorRef ?? '';
  const stray =
    value !== '' && declarations.errors.every((error) => error.id !== value);
  const issue = itemIssue({
    issues,
    codes: [
      'unknown-error',
      'missing-error-reference',
      'missing-error-code',
      'event-definition-not-allowed',
    ],
    nodeId: node.id,
    itemId: definition.id,
  });
  return (
    <>
      <CFormSelect
        id={id}
        label={label}
        size="sm"
        aria-describedby={issue ? noteId : undefined}
        aria-invalid={issue ? true : undefined}
        invalid={issue !== undefined}
        value={value}
        onChange={(event) =>
          applyDefinitionStep(
            block,
            chooseError({
              data: node.data,
              declarations,
              definitionId: definition.id,
              errorRef: event.target.value || undefined,
            }),
          )
        }
      >
        <option value="">
          {role === 'catch' ? 'Qualquer erro' : 'Escolha o erro'}
        </option>
        {declarations.errors.map((error) => (
          <option key={error.id} value={error.id}>
            {errorLabel(error)}
          </option>
        ))}
        {stray ? <option value={value}>Erro que não existe</option> : null}
      </CFormSelect>
      {issue ? (
        <div id={noteId} className="invalid-feedback d-block">
          {issue.message}
        </div>
      ) : null}
      {creating ? (
        <NewErrorForm
          codeRequired={role === 'throw'}
          onCancel={() => setCreating(false)}
          onCreate={({ name, errorCode }) => {
            commands.createErrorFor({
              nodeId: node.id,
              definitionId: definition.id,
              name,
              errorCode,
            });
            setCreating(false);
          }}
        />
      ) : (
        <CButton
          color="link"
          size="sm"
          className="p-0"
          onClick={() => setCreating(true)}
        >
          Novo erro
        </CButton>
      )}
    </>
  );
}

export interface EventDefinitionRowProps {
  readonly block: EventBlock;
  readonly definition: EventDefinition;
  /** A posição entre as definições do evento, a partir de 1. */
  readonly position: number;
  /** As definições da mesma lista (contidas ou referidas), para a ordem. */
  readonly siblings: readonly string[];
  readonly reusable: boolean;
}

/** Uma definição de erro do evento: o erro, os dados dela, a ordem e a remoção. */
export function EventDefinitionRow({
  block,
  definition,
  position,
  siblings,
  reusable,
}: Readonly<EventDefinitionRowProps>) {
  const { node, declarations, role } = block;
  const label = `Erro ${position}`;
  const index = siblings.indexOf(definition.id);
  const target = { data: node.data, declarations, definitionId: definition.id };

  const move = (offset: -1 | 1) =>
    applyStep(block, moveDefinition({ ...target, offset }));

  return (
    <li className="border rounded p-2 mb-2" aria-label={label}>
      {reusable ? (
        <p className="small mb-1">
          <span className="fw-semibold">{`${label}: `}</span>
          {reusableDefinitionLabel({
            declarations,
            definitionId: definition.id,
          })}
        </p>
      ) : (
        <DefinitionChoice block={block} definition={definition} label={label} />
      )}
      {role === 'throw' ? (
        <ThrownPayload block={block} definition={definition} />
      ) : (
        <CaptureKey block={block} definition={definition} />
      )}
      <div className="d-flex gap-1 justify-content-end mt-1">
        {siblings.length > 1 ? (
          <>
            <CButton
              color="secondary"
              variant="ghost"
              size="sm"
              disabled={index <= 0}
              aria-label={`Subir o erro ${position}`}
              onClick={() => move(-1)}
            >
              <CIcon icon={cilArrowTop} aria-hidden="true" />
            </CButton>
            <CButton
              color="secondary"
              variant="ghost"
              size="sm"
              disabled={index >= siblings.length - 1}
              aria-label={`Descer o erro ${position}`}
              onClick={() => move(1)}
            >
              <CIcon icon={cilArrowBottom} aria-hidden="true" />
            </CButton>
          </>
        ) : null}
        <CButton
          color="danger"
          variant="ghost"
          size="sm"
          aria-label={`Remover o erro ${position}`}
          onClick={() => applyStep(block, removeDefinition(target))}
        >
          <CIcon icon={cilTrash} aria-hidden="true" />
        </CButton>
      </div>
    </li>
  );
}
