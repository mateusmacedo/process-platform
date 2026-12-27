import { CFormInput, CFormTextarea } from '@coreui/react';
import { useId } from 'react';

import { activityResultOf } from '../activity-choices';
import { useActivityChoicesContext } from '../activity-choices-context';
import { useDeclarations } from '../declarations-context';
import { notationCaption } from '../model/block-notation';
import {
  hasBranches,
  hasStepFields,
  kindOf,
  specOf,
} from '../model/block-specs';
import type { GraphNode } from '../model/blocks';
import { hasDataKey, offeredSteps, upstreamIds } from '../model/data-catalog';
import { isDataObject } from '../model/data-links';
import { definitionsOf } from '../model/declarations';
import { declaredInputs } from '../model/declared-inputs';
import type { Lane } from '../model/document';
import type { ProcessIssue } from '../model/issues';
import { nodeNotation } from '../model/node-notation';
import { type DataPick, keysToPin } from '../model/pinned-keys';
import { readInputs } from '../model/read-inputs';
import { returnsWithoutLoop } from '../model/undeclared-cycle';
import type { ProcessGraph, ProcessNode } from '../process-graph';
import { AvailableData } from './available-data';
import { BlockActions } from './block-actions';
import { BlockEvents } from './block-events';
import { BlockFields } from './block-fields';
import { BranchEditor, type RuleSupport } from './branch-editor';
import { CalledInputs } from './called-inputs';
import { CycleNote } from './cycle-note';
import { DataMappingsEditor } from './data-mappings-editor';
import { DataObjectLinks } from './data-object-links';
import { ForEachFields } from './for-each-fields';
import { IssueList } from './issue-list';
import type { PanelCommands } from './panel-commands';
import { RepetitionFields } from './repetition-fields';
import { ScriptField } from './script-field';
import { SelectionActions } from './selection-actions';
import { StepFieldsSummary } from './step-fields-summary';
import { SubprocessCallField } from './subprocess-call-field';

export interface BlockPropertiesProps {
  readonly node: ProcessNode;
  readonly graph: ProcessGraph;
  readonly lanes: readonly Lane[];
  readonly issues: readonly ProcessIssue[];
  readonly commands: PanelCommands;
  /** Subprocesso dono do canvas aberto; sem ele, o canvas é o do processo. */
  readonly owner?: GraphNode;
}

const NO_DATA_BEFORE_ACTIVITY =
  'Nenhum bloco antes da atividade oferece dados para calcular o tempo.';

/**
 * Propriedades do bloco selecionado: tipo, título, campos do tipo, a lista e o teto do "para cada", campos a
 * preencher, o script, entradas e saídas de dados, ramos, os dados que as expressões dele podem ler, ações, problemas, duplicar
 * e excluir.
 *
 * WHY: o relógio do evento de borda arma quando a atividade começa, então a expressão dele lê o que veio antes da
 * atividade, e não o que ela produz.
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
  const choices = useActivityChoicesContext();
  const declarations = useDeclarations();
  const activityResult = activityResultOf(choices, declarations);
  const boundary = kind === 'exception';
  const upstream = upstreamIds({
    graph,
    nodeId: boundary ? (node.parentId ?? node.id) : node.id,
  });
  const timed = definitionsOf(node.data, declarations).some(
    (definition) => definition.type === 'timer',
  );
  const available = offeredSteps({
    graph,
    activityResult,
    declarations,
  }).filter((step) => upstream.has(step.nodeId));
  const inputs =
    owner === undefined ? readInputs(graph) : [...declaredInputs(owner)];

  function pinKeys(pick: DataPick) {
    const { nodeId, fieldId } = pick;
    const { stepKey, fieldKey } = keysToPin({ graph, pick });
    if (stepKey !== undefined) {
      commands.updateBlock({ nodeId, patch: { key: stepKey } });
    }
    if (fieldKey !== undefined && fieldId !== undefined) {
      commands.updateStepField({ nodeId, fieldId, patch: { key: fieldKey } });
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
      <BlockEvents
        node={node}
        graph={graph}
        issues={issues}
        commands={commands}
        nested={owner !== undefined}
      />
      {kind === 'merge' && returnsWithoutLoop({ graph, mergeId: node.id }) ? (
        <CycleNote />
      ) : null}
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
      <RepetitionFields
        node={node}
        graph={graph}
        steps={available}
        issues={issues}
        onChange={(change) =>
          commands.updateBlock({ nodeId: node.id, ...change })
        }
        onPick={pinKeys}
      />
      {isDataObject(node) ? (
        <DataObjectLinks node={node} graph={graph} commands={commands} />
      ) : null}
      {hasStepFields(kind) ? (
        <StepFieldsSummary
          node={node}
          issues={issues}
          onOpen={() => commands.openFormBuilder(node.id)}
        />
      ) : null}
      {kind === 'script-task' ? (
        <ScriptField
          node={node}
          issues={issues}
          update={(patch) => commands.updateBlock({ nodeId: node.id, patch })}
        />
      ) : null}
      {kind === 'subprocess' ? (
        <>
          <SubprocessCallField
            node={node}
            issues={issues}
            commands={commands}
          />
          <CalledInputs node={node} commands={commands} />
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
      {hasDataKey(kind) || timed ? (
        <AvailableData
          steps={available}
          inputs={inputs}
          fromCall={owner === undefined}
          emptyText={boundary ? NO_DATA_BEFORE_ACTIVITY : undefined}
          onPick={pinKeys}
        />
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
