import { cilArrowBottom, cilArrowTop, cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';
import { kindOf } from '../model/block-specs';
import type {
  DeclaredEventDefinition,
  EventDefinition,
} from '../model/declarations';
import {
  chooseDeclaration,
  moveDefinition,
  removeDefinition,
} from '../model/event-data';
import {
  declaredOfType,
  definitionRef,
  EVENT_TYPE_SPECS,
  reusableDefinitionLabel,
  triggerWords,
} from '../model/event-types';
import type { ProcessNode } from '../process-graph';
import { DeclarationOptions } from './declaration-options';
import { ContainedOperation } from './definition-operation';
import { EndEffect } from './end-effect';
import { applyDefinitionStep, applyStep, type EventBlock } from './event-block';
import { CaptureKey, ThrownPayload } from './event-payload-fields';
import { itemIssue } from './expression-input';
import { MessageCriterionNote } from './message-criterion-note';
import { NewDeclarationForm } from './new-declaration-form';
import { StartMessageNote } from './start-message-note';
import { StartTimerFields } from './start-timer-fields';
import { TimerDefinitionFields } from './timer-definition-fields';

/** O Início começa por um sinal ou por uma mensagem só, e nunca por qualquer um. */
function isStart(node: ProcessNode): boolean {
  return kindOf(node) === 'start';
}

interface DefinitionChoiceProps {
  readonly block: EventBlock;
  readonly definition: DeclaredEventDefinition;
  readonly label: string;
}

/** A declaração da definição contida no bloco, com o atalho para criar uma nova. */
function DefinitionChoice({
  block,
  definition,
  label,
}: Readonly<DefinitionChoiceProps>) {
  const id = useId();
  const noteId = useId();
  const [creating, setCreating] = useState(false);
  const { node, declarations, role, issues, commands } = block;
  const { type } = definition;
  const spec = EVENT_TYPE_SPECS[type];
  const declared = declaredOfType(declarations, type);
  const value = definitionRef(definition) ?? '';
  const stray = value !== '' && declared.every((item) => item.id !== value);
  const issue = itemIssue({
    issues,
    codes: [
      `unknown-${type}`,
      `missing-${type}-reference`,
      `missing-${type}-code`,
      'repeated-boundary-declaration',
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
            chooseDeclaration({
              data: node.data,
              declarations,
              definitionId: definition.id,
              ref: event.target.value || undefined,
            }),
          )
        }
      >
        <option value="">
          {role === 'catch' && !isStart(node)
            ? spec.anyOption
            : spec.chooseOption}
        </option>
        <DeclarationOptions block={block} type={type} />
        {stray ? <option value={value}>{spec.missingOption}</option> : null}
      </CFormSelect>
      {issue ? (
        <div id={noteId} className="invalid-feedback d-block">
          {issue.message}
        </div>
      ) : null}
      {creating ? (
        <NewDeclarationForm
          type={type}
          codeRequired={role === 'throw'}
          onCancel={() => setCreating(false)}
          onCreate={({ name, code }) => {
            commands.createDeclarationFor({
              nodeId: node.id,
              definitionId: definition.id,
              type,
              name,
              code,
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
          {spec.createButton}
        </CButton>
      )}
    </>
  );
}

interface ContainedDefinitionProps {
  readonly block: EventBlock;
  readonly definition: EventDefinition;
  readonly label: string;
}

/** O que a definição contida no bloco pede: a declaração que ela refere ou, no tempo, quando ela vence. O término não pede nada. */
function ContainedDefinition({
  block,
  definition,
  label,
}: Readonly<ContainedDefinitionProps>) {
  switch (definition.type) {
    case 'timer': {
      const TimerFields = isStart(block.node)
        ? StartTimerFields
        : TimerDefinitionFields;
      return (
        <TimerFields block={block} definition={definition} label={label} />
      );
    }
    case 'terminate':
      return <p className="small fw-semibold mb-0">{label}</p>;
    default:
      return (
        <DefinitionChoice block={block} definition={definition} label={label} />
      );
  }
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

/** Uma definição do evento: a declaração ou o tempo dela, os dados, a ordem e a remoção. */
export function EventDefinitionRow({
  block,
  definition,
  position,
  siblings,
  reusable,
}: Readonly<EventDefinitionRowProps>) {
  const { node, declarations, role } = block;
  const { title, noun, article } = triggerWords(definition.type);
  const MessageNote = isStart(node) ? StartMessageNote : MessageCriterionNote;
  const label = `${title} ${position}`;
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
        <ContainedDefinition
          block={block}
          definition={definition}
          label={label}
        />
      )}
      {kindOf(node) === 'end' ? <EndEffect type={definition.type} /> : null}
      {!reusable && definition.type === 'message' ? (
        <ContainedOperation
          block={block}
          definition={definition}
          position={position}
        />
      ) : null}
      {role === 'catch' && definition.type === 'message' ? (
        <MessageNote
          messageRef={definitionRef(definition)}
          declarations={declarations}
        />
      ) : null}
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
              aria-label={`Subir ${article} ${noun} ${position}`}
              onClick={() => move(-1)}
            >
              <CIcon icon={cilArrowTop} aria-hidden="true" />
            </CButton>
            <CButton
              color="secondary"
              variant="ghost"
              size="sm"
              disabled={index >= siblings.length - 1}
              aria-label={`Descer ${article} ${noun} ${position}`}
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
          aria-label={`Remover ${article} ${noun} ${position}`}
          onClick={() => applyStep(block, removeDefinition(target))}
        >
          <CIcon icon={cilTrash} aria-hidden="true" />
        </CButton>
      </div>
    </li>
  );
}
