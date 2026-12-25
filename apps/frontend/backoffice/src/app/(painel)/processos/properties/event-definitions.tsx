import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import { kindOf } from '../model/block-specs';
import {
  definitionsOf,
  type EventDefinitionType,
  hasEventDefinitions,
} from '../model/declarations';
import {
  addDefinition,
  addReference,
  type EventPatch,
} from '../model/event-data';
import {
  EVENT_TYPE_SPECS,
  reusableDefinitionLabel,
} from '../model/event-types';
import { applyDefinitionStep, type EventBlock } from './event-block';
import { EventDefinitionRow } from './event-definition-row';

const TITLE = {
  throw: 'Eventos lançados',
  catch: 'Eventos capturados',
} as const;

function emptyText({ node, role }: EventBlock): string {
  const kind = kindOf(node);
  if (kind === 'throw-event') {
    return 'Sem evento: o bloco apenas segue o fluxo.';
  }
  if (kind === 'wait-event') {
    return 'Sem sinal nem mensagem, vale o evento aguardado.';
  }
  return role === 'throw'
    ? 'Sem evento: o fim encerra o caminho com o desfecho.'
    : 'Sem evento escolhido, a borda só é acionada por uma pessoa.';
}

// WHY: a captura de erro sempre interrompe a atividade; a de escalação, a de sinal e a de mensagem deixam a pessoa
// escolher.
function withInterruption(
  block: EventBlock,
  type: EventDefinitionType,
  patch: EventPatch,
): EventPatch {
  const forced = kindOf(block.node) === 'exception' && type === 'error';
  return forced ? { ...patch, interrupting: true } : patch;
}

/** Uma definição nova no bloco. */
function addContained(block: EventBlock, type: EventDefinitionType) {
  const { node, declarations, commands } = block;
  const patch = addDefinition({
    data: node.data,
    declarations,
    definition: { id: commands.createId(), type },
  });
  applyDefinitionStep(block, withInterruption(block, type, patch));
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
  applyDefinitionStep(block, withInterruption(block, type, patch));
}

interface AddControlsProps {
  readonly block: EventBlock;
}

/** Os jeitos de ligar o evento ao que ele lança ou captura: uma definição do bloco ou uma reutilizável. */
function AddControls({ block }: Readonly<AddControlsProps>) {
  const reusableId = useId();
  const { node, declarations, types } = block;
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
            {EVENT_TYPE_SPECS[type].addButton}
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
  const { node, declarations, role } = block;
  const definitions = definitionsOf(node.data, declarations);
  const contained = (node.data.eventDefinitions ?? []).map((item) => item.id);
  const refs = node.data.eventDefinitionRefs ?? [];
  const takesMore = node.data.exceptionTrigger !== 'timeout';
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
      {takesMore ? <AddControls block={block} /> : null}
    </section>
  );
}
