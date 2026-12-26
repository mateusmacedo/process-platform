import { CFormFeedback, CFormInput } from '@coreui/react';
import { useId } from 'react';
import {
  blockName,
  kindOf,
  PAIRED_SPLIT,
  usesActivity,
} from '../model/block-specs';
import type { BlockData, EndOutcome } from '../model/blocks';
import {
  type BlockField,
  FIELD_LABEL,
  FIELDS_BY_KIND,
  fieldLabel,
} from '../model/conversion';
import type { Lane } from '../model/document';
import { OUTCOMES } from '../model/fields';
import type { ProcessIssue } from '../model/issues';
import { sendsMessage, sentByPlatform } from '../model/message-tasks';
import type { ProcessGraph, ProcessNode } from '../process-graph';
import { ActivityFields } from './activity-fields';
import { AssigneeField } from './assignee-field';
import { BlockOperationField } from './block-operation-field';
import { AutomaticField, KeyField } from './data-fields';
import { CollectionField, ItemRefField } from './data-object-fields';
import { EVENT_FIELDS, EventField } from './event-fields';
import {
  dueInPatch,
  ExpiryAssigneeField,
  ExpiryPolicyField,
} from './expiry-fields';
import {
  Choice,
  type FieldProps,
  TEXTAREA_FIELDS,
  TextField,
  type Update,
} from './field-controls';
import { InterruptingField } from './interrupting-field';
import { MaxPassesField } from './max-passes-field';
import { MessageFields } from './message-fields';
import { MilestoneField } from './milestone-field';
import { OldMessageTexts } from './old-message-texts';
import type { PanelCommands } from './panel-commands';
import { PriorityField, SubjectField } from './task-brief-fields';
import { OptionalDuration } from './time-inputs';

/**
 * Campos que o painel desenha à parte: os ramos no editor de ramos, os campos a preencher e as entradas e saídas de
 * dados nos editores deles, a lista e o teto do "para cada", que dependem das etapas anteriores, o canvas interno
 * pela navegação, a conexão e as entradas da atividade, que dependem da atividade escolhida e vêm junto dela, o canal e
 * o conteúdo do envio, que aparecem junto do destinatário, a chave dos dados recebidos, que vem junto da mensagem, o
 * script, que vem depois dos resultados que ele devolve, e o gatilho da borda, que sai das definições de evento.
 */
const SEPARATE_FIELDS = new Set<BlockField>([
  'branches',
  'defaultBranchId',
  'process',
  'fields',
  'scriptFormat',
  'script',
  'dataInputs',
  'dataOutputs',
  'source',
  'maxConcurrency',
  'connectionId',
  'inputMappings',
  'channel',
  'content',
  'outputKey',
  'eventDefinitions',
  'eventDefinitionRefs',
  'eventInputs',
  'eventOutputs',
  'exceptionTrigger',
  'timeout',
]);

/** Campos que são de fato texto: nomes de sistema, operação, evento e objetivo. */
const TEXT_FIELDS = new Set<BlockField>([
  'system',
  'operation',
  'eventName',
  'goal',
]);

/**
 * Os campos de texto livre que a atividade ou a mensagem escolhida substitui.
 *
 * WHY: com a atividade, quem opera o bloco é ela e a conexão (ADR 0044), e "Destinatário" ao lado do "Para" da entrada
 * leva a preencher o campo errado; com a mensagem declarada, é a plataforma que a entrega. O que já foi escrito segue
 * no documento, só sai da tela.
 */
const FREE_TEXT_OF_ACTIVITY = new Set<BlockField>([
  'system',
  'operation',
  'inputs',
  'outputs',
  'recipient',
  'channel',
  'content',
]);

function hasActivity(node: ProcessNode): boolean {
  const { activityType } = node.data;
  return (
    usesActivity(kindOf(node)) &&
    activityType !== undefined &&
    activityType.trim() !== ''
  );
}

function isShown(node: ProcessNode, field: BlockField): boolean {
  if (SEPARATE_FIELDS.has(field)) {
    return false;
  }
  if (field === 'activityType') {
    return !sentByPlatform(node);
  }
  const replacesFreeText = sendsMessage(node) || hasActivity(node);
  return !(FREE_TEXT_OF_ACTIVITY.has(field) && replacesFreeText);
}

/** Escolher "Outro" abre o nome do desfecho; escolher da lista apaga um nome antigo. */
export function outcomePatch(outcome: EndOutcome): Partial<BlockData> {
  return outcome === 'other'
    ? { outcome, outcomeLabel: '' }
    : { outcome, outcomeLabel: undefined };
}

/** Com raias, o papel é o da raia e muda pela raia; sem raias, é o nome digitado. */
function RoleField({ node, lanes, update }: Readonly<FieldProps>) {
  const id = useId();
  const kind = kindOf(node);
  const label = fieldLabel({ kind, field: 'role' });
  if (lanes.length > 0) {
    const role = node.data.role?.trim();
    const owner = kind === 'approval' ? 'aprovação' : 'tarefa';
    return (
      <p className="small mb-3">
        <span className="fw-semibold">{label}:</span>{' '}
        {role || `escolha a raia da ${owner} abaixo`}
      </p>
    );
  }
  return (
    <CFormInput
      id={id}
      label={label}
      className="mb-3"
      value={node.data.role ?? ''}
      onChange={(event) => update({ role: event.target.value })}
    />
  );
}

function OutcomeLabelField({ node, update }: Readonly<FieldProps>) {
  const id = useId();
  const feedbackId = useId();
  if (node.data.outcome !== 'other') {
    return null;
  }
  const blank = (node.data.outcomeLabel ?? '').trim() === '';
  return (
    <div className="mb-3">
      <CFormInput
        id={id}
        label={FIELD_LABEL.outcomeLabel}
        required
        invalid={blank}
        aria-describedby={blank ? feedbackId : undefined}
        value={node.data.outcomeLabel ?? ''}
        onChange={(event) => update({ outcomeLabel: event.target.value })}
      />
      {blank ? (
        <CFormFeedback invalid id={feedbackId} className="d-block">
          Dê um nome ao desfecho.
        </CFormFeedback>
      ) : null}
    </div>
  );
}

function PairSelect({ node, graph, update }: Readonly<FieldProps>) {
  const splitKind = PAIRED_SPLIT[kindOf(node)];
  const options = graph.nodes
    .filter((candidate) => kindOf(candidate) === splitKind)
    .map((split) => ({ value: split.id, label: blockName(split) }));
  return (
    <Choice
      label={FIELD_LABEL.pairId}
      value={node.data.pairId}
      options={options}
      placeholder="Escolha a abertura"
      onChange={(pairId) => update({ pairId })}
    />
  );
}

/** O controle de cada campo, conforme o propósito dele. */
function FieldControl(props: Readonly<FieldProps>) {
  const { field, node, update } = props;
  const { data } = node;
  if (EVENT_FIELDS.has(field)) {
    return <EventField {...props} />;
  }
  switch (field) {
    case 'role':
      return <RoleField {...props} />;
    case 'assignee':
      return <AssigneeField {...props} />;
    case 'dueIn':
      return (
        <OptionalDuration
          toggleLabel="Tem prazo de atendimento (abre a saída Prazo expirado)"
          label={FIELD_LABEL.dueIn}
          value={data.dueIn}
          onChange={(dueIn) => update(dueInPatch(dueIn))}
        />
      );
    case 'compensationAssignee':
      return data.compensation?.trim() ? <AssigneeField {...props} /> : null;
    case 'onExpiry':
      return <ExpiryPolicyField {...props} />;
    case 'expiryAssignee':
      return <ExpiryAssigneeField {...props} />;
    case 'recipient':
      return <OldMessageTexts data={data} update={update} />;
    case 'pairId':
      return <PairSelect {...props} />;
    case 'outcome':
      return (
        <Choice
          label={FIELD_LABEL.outcome}
          value={data.outcome}
          options={OUTCOMES}
          placeholder="Escolha o desfecho"
          onChange={(outcome) => update(outcomePatch(outcome))}
        />
      );
    case 'outcomeLabel':
      return <OutcomeLabelField {...props} />;
    case 'key':
      return <KeyField {...props} />;
    case 'automatic':
      return <AutomaticField {...props} />;
    case 'collection':
      return <CollectionField {...props} />;
    case 'itemRef':
      return <ItemRefField {...props} />;
    case 'milestone':
      return <MilestoneField {...props} />;
    case 'maxPasses':
      return <MaxPassesField {...props} />;
    case 'subject':
      return <SubjectField {...props} />;
    case 'priority':
      return <PriorityField {...props} />;
    default:
      return TEXT_FIELDS.has(field) || TEXTAREA_FIELDS.has(field) ? (
        <TextField {...props} />
      ) : null;
  }
}

export interface BlockFieldsProps {
  readonly node: ProcessNode;
  readonly graph: ProcessGraph;
  readonly lanes: readonly Lane[];
  readonly issues: readonly ProcessIssue[];
  readonly commands: PanelCommands;
}

/** Os campos próprios do tipo do bloco, na ordem de `FIELDS_BY_KIND`, cada um com o controle do seu propósito. */
export function BlockFields({
  node,
  graph,
  lanes,
  issues,
  commands,
}: Readonly<BlockFieldsProps>) {
  const update: Update = (patch) =>
    commands.updateBlock({ nodeId: node.id, patch });
  const fields = FIELDS_BY_KIND[kindOf(node)].filter((field) =>
    isShown(node, field),
  );
  return (
    <>
      {fields.map((field) => {
        if (field === 'activityType') {
          return (
            <ActivityFields
              key={field}
              node={node}
              graph={graph}
              issues={issues}
              commands={commands}
            />
          );
        }
        if (field === 'operationRef') {
          return (
            <BlockOperationField
              key={field}
              node={node}
              issues={issues}
              commands={commands}
            />
          );
        }
        if (field === 'messageRef') {
          return (
            <MessageFields
              key={field}
              node={node}
              issues={issues}
              commands={commands}
            />
          );
        }
        if (field === 'interrupting') {
          return (
            <InterruptingField
              key={field}
              node={node}
              issues={issues}
              update={update}
            />
          );
        }
        return (
          <FieldControl
            key={field}
            field={field}
            node={node}
            graph={graph}
            issues={issues}
            lanes={lanes}
            update={update}
          />
        );
      })}
    </>
  );
}
