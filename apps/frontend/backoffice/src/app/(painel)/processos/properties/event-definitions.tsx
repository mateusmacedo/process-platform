import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import { kindOf } from '../model/block-specs';
import {
  definitionsOf,
  type EventDefinition,
  type EventTriggerType,
  hasEventDefinitions,
} from '../model/declarations';
import {
  addDefinition,
  addReference,
  type EventPatch,
} from '../model/event-data';
import { reusableDefinitionLabel, triggerWords } from '../model/event-types';
import { newTimerDefinition } from '../model/timer-definition';
import { applyDefinitionStep, type EventBlock } from './event-block';
import { EventDefinitionRow } from './event-definition-row';
import { blockIssue } from './expression-input';

const TITLE = {
  throw: 'Eventos lançados',
  catch: 'Eventos capturados',
} as const;

/** WHY: sem gatilho, o motor só captura o erro na borda que interrompe; a outra espera que uma pessoa a acione. */
function noTriggerText({ node }: EventBlock): string {
  const effect =
    node.data.interrupting === false
      ? 'sem interromper a atividade, a borda só é acionada por uma pessoa.'
      : 'a borda captura qualquer erro da atividade, e uma pessoa também a aciona.';
  return `Nenhum gatilho escolhido: ${effect} Para outro gatilho, escolha o tipo do evento.`;
}

function emptyText(block: EventBlock): string {
  const { node, role } = block;
  const kind = kindOf(node);
  if (kind === 'throw-event') {
    return 'Sem evento: o bloco apenas segue o fluxo.';
  }
  if (kind === 'wait-event') {
    return 'Sem sinal nem mensagem, vale o evento aguardado.';
  }
  return role === 'throw'
    ? 'Sem evento: o fim encerra o caminho com o desfecho.'
    : noTriggerText(block);
}

function capturesError({ node, declarations }: EventBlock): boolean {
  return definitionsOf(node.data, declarations).some(
    (definition) => definition.type === 'error',
  );
}

interface AddedParams {
  readonly block: EventBlock;
  readonly type: EventTriggerType;
  readonly patch: EventPatch;
}

/**
 * WHY: a captura de erro sempre interrompe a atividade. A de escalação nasce ao lado dela, porque escalar é avisar sem
 * parar o trabalho; a pessoa pode mudar, como nos demais gatilhos.
 */
function withInterruption({ block, type, patch }: AddedParams): EventPatch {
  if (kindOf(block.node) !== 'exception') {
    return patch;
  }
  if (type === 'error') {
    return { ...patch, interrupting: true };
  }
  return type === 'escalation' && !capturesError(block)
    ? { ...patch, interrupting: false }
    : patch;
}

interface NewDefinitionParams {
  readonly id: string;
  readonly type: EventTriggerType;
}

function newDefinition({ id, type }: NewDefinitionParams): EventDefinition {
  return type === 'timer' ? newTimerDefinition(id) : { id, type };
}

/** Uma definição nova no bloco. */
function addContained(block: EventBlock, type: EventTriggerType) {
  const { node, declarations, commands } = block;
  const patch = addDefinition({
    data: node.data,
    declarations,
    definition: newDefinition({ id: commands.createId(), type }),
  });
  applyDefinitionStep(block, withInterruption({ block, type, patch }));
}

function addShared(block: EventBlock, definitionId: string) {
  const { node, declarations } = block;
  const patch = addReference({
    data: node.data,
    declarations,
    definitionId,
  });
  const found = declarations.eventDefinitions.find(
    (definition) => definition.id === definitionId,
  );
  const type = found?.type ?? 'error';
  applyDefinitionStep(block, withInterruption({ block, type, patch }));
}

/** Os gatilhos que o evento ainda aceita: um relógio só, e quantos quiser dos demais. */
function offeredTypes(block: EventBlock): readonly EventTriggerType[] {
  const { node, declarations, types } = block;
  const timed = definitionsOf(node.data, declarations).some(
    (definition) => definition.type === 'timer',
  );
  return timed ? types.filter((type) => type !== 'timer') : types;
}

interface AddControlsProps {
  readonly block: EventBlock;
}

/** Os jeitos de ligar o evento ao que ele lança ou captura: uma definição do bloco ou uma reutilizável. */
function AddControls({ block }: Readonly<AddControlsProps>) {
  const reusableId = useId();
  const { node, declarations } = block;
  const types = offeredTypes(block);
  const used = new Set(node.data.eventDefinitionRefs);
  const offered = declarations.eventDefinitions.filter(
    (definition) => !used.has(definition.id) && types.includes(definition.type),
  );
  return (
    <>
      <div className="d-flex flex-wrap gap-2 mb-2">
        {types.map((type) => (
          <CButton
            key={type}
            color="secondary"
            variant="outline"
            size="sm"
            onClick={() => addContained(block, type)}
          >
            <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
            {triggerWords(type).addButton}
          </CButton>
        ))}
      </div>
      {offered.length === 0 ? null : (
        <CFormSelect
          id={reusableId}
          label="Usar uma definição reutilizável"
          size="sm"
          value=""
          onChange={(event) => {
            if (event.target.value !== '') {
              addShared(block, event.target.value);
            }
          }}
        >
          <option value="">Escolha a definição</option>
          {offered.map((definition) => (
            <option key={definition.id} value={definition.id}>
              {reusableDefinitionLabel({
                declarations,
                definitionId: definition.id,
              })}
            </option>
          ))}
        </CFormSelect>
      )}
    </>
  );
}

export interface EventDefinitionsProps {
  readonly block: EventBlock;
}

/** O que um evento lança ou captura, na ordem em que vale. */
export function EventDefinitions({ block }: Readonly<EventDefinitionsProps>) {
  const titleId = useId();
  const { node, declarations, role, issues } = block;
  const definitions = definitionsOf(node.data, declarations);
  const contained = (node.data.eventDefinitions ?? []).map((item) => item.id);
  const refs = node.data.eventDefinitionRefs ?? [];
  const missing = blockIssue({
    issues,
    codes: ['boundary-without-definition'],
    nodeId: node.id,
  });
  return (
    <section aria-labelledby={titleId} className="mb-3">
      <h3 id={titleId} className="small fw-semibold mb-1">
        {TITLE[role]}
      </h3>
      {hasEventDefinitions(node.data) ? (
        <ul className="list-unstyled mb-0">
          {definitions.map((definition, index) => {
            const reusable = !contained.includes(definition.id);
            return (
              <EventDefinitionRow
                key={definition.id}
                block={block}
                definition={definition}
                position={index + 1}
                reusable={reusable}
                siblings={reusable ? refs : contained}
              />
            );
          })}
        </ul>
      ) : (
        <p className="small text-body-secondary mb-2">{emptyText(block)}</p>
      )}
      {missing === undefined ? null : (
        <p className="invalid-feedback d-block">{missing.message}</p>
      )}
      <AddControls block={block} />
    </section>
  );
}
