import { CFormInput, CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import { isDataKey } from '@/shared/process/data-keys';

import { activityResultOf } from '../activity-choices';
import { useActivityChoicesContext } from '../activity-choices-context';
import { useDeclarations } from '../declarations-context';
import { nodeNotation, notationCaption } from '../model/block-notation';
import {
  hasBranches,
  hasStepFields,
  kindOf,
  specOf,
} from '../model/block-specs';
import type { GraphNode } from '../model/blocks';
import { hasDataKey, offeredSteps, upstreamIds } from '../model/data-catalog';
import { hasEventDefinitions } from '../model/declarations';
import { declaredInputs } from '../model/declared-inputs';
import type { Lane } from '../model/document';
import type { ProcessIssue } from '../model/issues';
import type { ProcessGraph, ProcessNode } from '../process-graph';
import { AvailableData } from './available-data';
import { BlockActions } from './block-actions';
import { BlockFields } from './block-fields';
import { BranchEditor, type RuleSupport } from './branch-editor';
import type { DataPick } from './condition-builder';
import { DataMappingsEditor } from './data-mappings-editor';
import { EVENT_CAPABILITY_BY_KIND, type EventCapability } from './event-block';
import { EventDefinitions } from './event-definitions';
import { ForEachFields } from './for-each-fields';
import { IssueList } from './issue-list';
import type { PanelCommands } from './panel-commands';
import { SelectionActions } from './selection-actions';
import { StepFieldsSummary } from './step-fields-summary';
import { SubprocessCallField } from './subprocess-call-field';

/**
 * Os blocos que lançam ou capturam definições; a borda de prazo só mostra as que sobraram, para serem removidas.
 */
function eventCapabilityOf(node: ProcessNode): EventCapability | undefined {
  const timedOut =
    kindOf(node) === 'exception' &&
    node.data.exceptionTrigger === 'timeout' &&
    !hasEventDefinitions(node.data);
  return timedOut ? undefined : EVENT_CAPABILITY_BY_KIND[kindOf(node)];
}

export interface BlockPropertiesProps {
  readonly node: ProcessNode;
  readonly graph: ProcessGraph;
  readonly lanes: readonly Lane[];
  readonly issues: readonly ProcessIssue[];
  readonly commands: PanelCommands;
  /** Subprocesso dono do canvas aberto; sem ele, o canvas é o do processo. */
  readonly owner?: GraphNode;
}

/**
 * Propriedades do bloco selecionado: tipo, título, campos do tipo, a lista e o teto do "para cada", campos a
 * preencher, entradas e saídas de dados, ramos, os dados que as expressões dele podem ler, ações, problemas, duplicar
 * e excluir.
 *
 * NOTE: `pinKeys` fixa as chaves que uma expressão passou a citar: a sugerida pelo nome vira a escrita, e renomear o
 * bloco ou o campo depois não quebra a expressão.
 */
export function BlockProperties({
  node,
  graph,
  lanes,
  issues,
  commands,
  owner,
}: Readonly<BlockPropertiesProps>) {
  const kind = kindOf(node);
  const spec = specOf(kind);
  const labelId = useId();
  const updateLabel = (label: string) =>
    commands.updateBlock({ nodeId: node.id, patch: { label } });
  const activityResult = activityResultOf(useActivityChoicesContext());
  const declarations = useDeclarations();
  const capability = eventCapabilityOf(node);
  const upstream = upstreamIds({ graph, nodeId: node.id });
  const available = offeredSteps({
    graph,
    activityResult,
    declarations,
  }).filter((step) => upstream.has(step.nodeId));
  const inputs = owner === undefined ? [] : [...declaredInputs(owner)];

  function pinKeys(pick: DataPick) {
    const picked = graph.nodes.find(
      (candidate) => candidate.id === pick.nodeId,
    );
    if (picked === undefined) {
      return;
    }
    if (hasDataKey(kindOf(picked)) && !isDataKey(picked.data.key?.trim())) {
      commands.updateBlock({
        nodeId: picked.id,
        patch: { key: pick.stepKey },
      });
    }
    const field = picked.data.fields?.find(
      (candidate) => candidate.id === pick.fieldId,
    );
    if (field !== undefined && !isDataKey(field.key?.trim())) {
      commands.updateStepField({
        nodeId: picked.id,
        fieldId: field.id,
        patch: { key: pick.dataKey },
      });
    }
  }

  function optionsOf(fieldId: string | undefined): readonly string[] {
    for (const candidate of graph.nodes) {
      const field = candidate.data.fields?.find((item) => item.id === fieldId);
      if (field !== undefined) {
        return (field.options ?? []).filter((option) => option.trim() !== '');
      }
    }
    return [];
  }

  const rules: RuleSupport = {
    steps: available,
    optionsOf,
    issues,
    onPick: pinKeys,
  };

  return (
    <>
      <p className="small text-body-secondary">
        <span className="fw-semibold">{spec.label}</span>: {spec.hint}
        <span className="d-block">
          {notationCaption(nodeNotation(node, declarations))}
        </span>
      </p>
      {kind === 'annotation' ? (
        <CFormTextarea
          id={labelId}
          label="Texto"
          rows={4}
          className="mb-3"
          value={node.data.label}
          onChange={(event) => updateLabel(event.target.value)}
        />
      ) : (
        <CFormInput
          id={labelId}
          label="Título"
          className="mb-3"
          value={node.data.label}
          onChange={(event) => updateLabel(event.target.value)}
        />
      )}
      <BlockFields
        node={node}
        graph={graph}
        lanes={lanes}
        issues={issues}
        commands={commands}
      />
      {capability === undefined ? null : (
        <EventDefinitions
          block={{
            node,
            graph,
            role: capability.role,
            types: capability.types,
            declarations,
            issues,
            commands,
          }}
        />
      )}
      {kind === 'for-each' ? (
        <ForEachFields
          node={node}
          graph={graph}
          steps={available}
          issues={issues}
          update={(patch) => commands.updateBlock({ nodeId: node.id, patch })}
          onPick={pinKeys}
        />
      ) : null}
      {hasStepFields(kind) ? (
        <StepFieldsSummary
          node={node}
          issues={issues}
          onOpen={() => commands.openFormBuilder(node.id)}
        />
      ) : null}
      {kind === 'subprocess' ? (
        <>
          <SubprocessCallField node={node} commands={commands} />
          <DataMappingsEditor
            node={node}
            list="dataInputs"
            issues={issues}
            commands={commands}
          />
          <DataMappingsEditor
            node={node}
            list="dataOutputs"
            issues={issues}
            commands={commands}
          />
        </>
      ) : null}
      {hasBranches(kind) ? (
        <BranchEditor node={node} commands={commands} rules={rules} />
      ) : null}
      {hasDataKey(kind) ? (
        <AvailableData steps={available} inputs={inputs} onPick={pinKeys} />
      ) : null}
      <BlockActions
        node={node}
        graph={graph}
        lanes={lanes}
        commands={commands}
      />
      <IssueList issues={issues} onSelect={commands.focusIssue} />
      <SelectionActions commands={commands} duplication="available" />
    </>
  );
}
