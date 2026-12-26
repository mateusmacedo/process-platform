import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import { kindOf } from '../model/block-specs';
import type { BlockKind } from '../model/blocks';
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

/** O título de quem tem nome próprio para a lista. */
const KIND_TITLE: Readonly<Partial<Record<BlockKind, string>>> = {
  end: 'Resultados do fim',
  timer: 'Tempo da espera',
};

/** Os problemas de um bloco a que falta a definição. */
const MISSING_CODES = [
  'boundary-without-definition',
  'missing-event-definition',
  'missing-duration',
];

const TIME_STANDS_ALONE =
  'O tempo fica sozinho no bloco. Para esperar por um tempo, remova antes os outros gatilhos.';

const RESULTS_ORDER =
  'Com mais de um resultado, a ordem é: mensagem, sinal, escalação, término e, por último, o erro.';

/** WHY: sem gatilho, o motor só captura o erro na borda que interrompe; a outra espera que uma pessoa a acione. */
function noTriggerText({ node }: EventBlock): string {
  const effect =
    node.data.interrupting === false
      ? 'sem interromper a atividade, a borda só é acionada por uma pessoa.'
      : 'a borda captura qualquer erro da atividade, e uma pessoa também a aciona.';
  return `Nenhum gatilho escolhido: ${effect} Para outro gatilho, escolha o tipo do evento.`;
}

/** WHY: a espera antiga diz o que aguarda pelo nome do evento, que só uma pessoa registra; sem nada, ela não se publica. */
function emptyWaitText({ node }: EventBlock): string {
  return node.data.eventName?.trim()
    ? 'Nenhum gatilho escolhido: vale o evento aguardado, que uma pessoa registra.'
    : 'Nenhum gatilho escolhido: escolha o evento que o bloco espera.';
}

function emptyText(block: EventBlock): string {
  const { node, role } = block;
  switch (kindOf(node)) {
    case 'throw-event':
      return 'Nenhum gatilho escolhido: o bloco é um marco. A execução registra a passagem por ele e segue.';
    case 'wait-event':
      return emptyWaitText(block);
    case 'timer':
      return 'Nenhum tempo escolhido: diga até quando a execução espera.';
    default:
      return role === 'throw'
        ? 'Sem resultado: o fim encerra o caminho com o desfecho.'
        : noTriggerText(block);
  }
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
  if (type === 'error') {
    return { ...patch, interrupting: true };
  }
  return type === 'escalation' && !capturesError(block)
    ? { ...patch, interrupting: false }
    : patch;
}

/**
 * O que a definição nova muda no resto do bloco.
 *
 * WHY: o prazo da espera e o evento de tempo seriam dois tempos no mesmo bloco, e o `process` recusa os dois juntos.
 */
function settled(params: AddedParams): EventPatch {
  const { block, type, patch } = params;
  if (kindOf(block.node) === 'exception') {
    return withInterruption(params);
  }
  return type === 'timer' ? { ...patch, deadline: undefined } : patch;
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
  applyDefinitionStep(block, settled({ block, type, patch }));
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
  applyDefinitionStep(block, settled({ block, type, patch }));
}

/**
 * Os gatilhos que o evento ainda aceita: um tempo e um término só, e quantos quiser dos demais. Fora da borda, o tempo não
 * divide o bloco com outro gatilho.
 */
function offeredTypes(block: EventBlock): readonly EventTriggerType[] {
  const { node, declarations, types } = block;
  const present = new Set(
    definitionsOf(node.data, declarations).map(({ type }) => type),
  );
  const onBoundary = kindOf(node) === 'exception';
  if (present.has('timer') && !onBoundary) {
    return [];
  }
  return types.filter((type) => {
    if (type === 'terminate') {
      return !present.has(type);
    }
    return (
      type !== 'timer' || (onBoundary ? !present.has(type) : present.size === 0)
    );
  });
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

/** O que vale para a lista inteira, quando há mais de uma definição ou uma escolha que ela impede. */
function listNote(block: EventBlock): string | undefined {
  const { node, declarations, types } = block;
  const definitions = definitionsOf(node.data, declarations);
  if (kindOf(node) === 'end') {
    return definitions.length > 1 ? RESULTS_ORDER : undefined;
  }
  const waitsForOther =
    kindOf(node) === 'wait-event' &&
    types.includes('timer') &&
    definitions.length > 0 &&
    definitions.every(({ type }) => type !== 'timer');
  return waitsForOther ? TIME_STANDS_ALONE : undefined;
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
    codes: MISSING_CODES,
    nodeId: node.id,
  });
  const note = listNote(block);
  return (
    <section aria-labelledby={titleId} className="mb-3">
      <h3 id={titleId} className="small fw-semibold mb-1">
        {KIND_TITLE[kindOf(node)] ?? TITLE[role]}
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
      {note === undefined ? null : <p className="form-text mb-2">{note}</p>}
    </section>
  );
}
