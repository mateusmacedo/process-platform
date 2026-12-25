import { CFormInput } from '@coreui/react';
import { useId } from 'react';

import { isDataKey } from '@/shared/process/data-keys';

import {
  type EventDefinition,
  type ItemProperty,
  propertiesOf,
} from '../model/declarations';
import {
  needsDataEntry,
  removeMapping,
  setOutputKey,
  setPayload,
} from '../model/event-data';
import { EVENT_TYPE_SPECS, structureOf } from '../model/event-types';
import type { EventBlock } from './event-block';
import { applyStep } from './event-block';
import { itemIssue } from './expression-input';
import { type PayloadRow, PayloadRows } from './payload-rows';

export interface EventDataFieldsProps {
  readonly block: EventBlock;
  readonly definition: EventDefinition;
}

/** "do erro", "da escalação", "do sinal". */
function ofNoun({ type }: EventDefinition): string {
  const { article, noun } = EVENT_TYPE_SPECS[type];
  return `d${article} ${noun}`;
}

/** Uma expressão por campo da estrutura do que é lançado, e as que sobraram de um campo que saiu dela. */
export function ThrownPayload({
  block,
  definition,
}: Readonly<EventDataFieldsProps>) {
  const { node, declarations, issues, commands } = block;
  const structure = structureOf(definition, declarations);
  const properties = structure === undefined ? [] : propertiesOf(structure);
  const input = node.data.eventInputs?.find(
    (entry) => entry.definitionId === definition.id,
  );

  function issueOf({ property, mapping }: PayloadRow) {
    return issues.find(
      (item) =>
        item.itemId === `${definition.id}.${property.name}` ||
        (mapping !== undefined && item.itemId === mapping.id),
    );
  }

  function write(property: ItemProperty, expression: string) {
    const patch = setPayload({
      data: node.data,
      declarations,
      definitionId: definition.id,
      property: property.name,
      expression,
      createId: commands.createId,
    });
    commands.updateBlock({
      nodeId: node.id,
      patch,
      typing: `${definition.id}.${property.name}`,
    });
  }

  return (
    <PayloadRows
      properties={properties}
      mappings={input?.mappings ?? []}
      owner={ofNoun(definition)}
      issueOf={issueOf}
      onWrite={write}
      onRemove={(mapping) =>
        applyStep(
          block,
          removeMapping({
            data: node.data,
            declarations,
            definitionId: definition.id,
            mappingId: mapping.id,
          }),
        )
      }
    />
  );
}

/** A chave com que as etapas seguintes leem os dados capturados. */
export function CaptureKey({
  block,
  definition,
}: Readonly<EventDataFieldsProps>) {
  const inputId = useId();
  const noteId = useId();
  const { node, declarations, issues, commands } = block;
  const output = node.data.eventOutputs?.find(
    (entry) => entry.definitionId === definition.id,
  );
  const data = node.data;
  if (
    output === undefined &&
    !needsDataEntry({ data, definition, declarations })
  ) {
    return null;
  }
  const key = output?.key ?? '';
  const invalid = key !== '' && !isDataKey(key);
  const issue = itemIssue({
    issues,
    codes: [
      'event-output-key',
      'missing-event-output',
      'event-output-without-structure',
    ],
    nodeId: node.id,
    itemId: definition.id,
  });
  const structure = structureOf(definition, declarations);
  const first =
    structure === undefined ? undefined : propertiesOf(structure)[0]?.name;
  const example =
    isDataKey(key) && first !== undefined ? ` em etapas.${key}.${first}` : '';
  return (
    <div className="mt-1">
      <CFormInput
        id={inputId}
        label="Chave dos dados capturados"
        size="sm"
        className="font-monospace"
        aria-describedby={noteId}
        invalid={invalid}
        aria-invalid={invalid ? true : undefined}
        spellCheck={false}
        autoCapitalize="none"
        value={key}
        onChange={(event) => {
          const patch = setOutputKey({
            data,
            declarations,
            definitionId: definition.id,
            key: event.target.value,
          });
          commands.updateBlock({
            nodeId: node.id,
            patch,
            typing: definition.id,
          });
        }}
      />
      <div
        id={noteId}
        className={invalid ? 'invalid-feedback d-block' : 'form-text'}
      >
        {issue?.message ??
          (invalid
            ? 'Use letras minúsculas, números e "_", começando por letra.'
            : `As etapas seguintes leem os dados ${ofNoun(definition)} por esta chave${example}.`)}
      </div>
    </div>
  );
}
