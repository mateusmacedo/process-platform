import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import {
  definitionsOf,
  hasEventDefinitions,
  reusableDefinitionLabel,
} from '../model/declarations';
import { addDefinition, addReference } from '../model/event-data';
import { applyDefinitionStep, type EventBlock } from './event-block';
import { EventDefinitionRow } from './event-definition-row';

const TITLE = { throw: 'Erros lançados', catch: 'Erros capturados' } as const;

const EMPTY_TEXT = {
  throw: 'Sem erro: o fim encerra o caminho com o desfecho.',
  catch: 'Sem erro escolhido, a borda só é acionada por uma pessoa.',
} as const;

/** Uma definição nova no bloco; a captura de erro sempre interrompe a atividade. */
function addContained(block: EventBlock) {
  const { node, declarations, role, commands } = block;
  const patch = addDefinition({
    data: node.data,
    declarations,
    definition: { id: commands.createId(), type: 'error' },
  });
  applyDefinitionStep(
    block,
    role === 'catch' ? { ...patch, interrupting: true } : patch,
  );
}

function addShared(block: EventBlock, definitionId: string) {
  const { node, declarations, role } = block;
  const patch = addReference({
    data: node.data,
    declarations,
    definitionId,
  });
  applyDefinitionStep(
    block,
    role === 'catch' ? { ...patch, interrupting: true } : patch,
  );
}

interface AddControlsProps {
  readonly block: EventBlock;
}

/** Os jeitos de ligar o evento a um erro: uma definição do próprio bloco ou uma reutilizável. */
function AddControls({ block }: Readonly<AddControlsProps>) {
  const reusableId = useId();
  const { node, declarations } = block;
  const used = new Set(node.data.eventDefinitionRefs);
  const offered = declarations.eventDefinitions.filter(
    (definition) => !used.has(definition.id),
  );
  return (
    <>
      <CButton
        color="secondary"
        variant="outline"
        size="sm"
        className="mb-2"
        onClick={() => addContained(block)}
      >
        <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
        Adicionar erro
      </CButton>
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

/** Os erros que um Fim lança ou que a borda de uma atividade captura, na ordem em que valem. */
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
        <p className="small text-body-secondary mb-2">{EMPTY_TEXT[role]}</p>
      )}
      {takesMore ? <AddControls block={block} /> : null}
    </section>
  );
}
