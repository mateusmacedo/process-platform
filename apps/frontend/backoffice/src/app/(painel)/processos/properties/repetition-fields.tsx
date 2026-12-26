import { useId } from 'react';

import { CheckField } from '@/shared/ui/check-field';

import { kindOf } from '../model/block-specs';
import type { BlockData } from '../model/blocks';
import { FIELD_LABEL } from '../model/conversion';
import { type OfferedStep, offeredSteps } from '../model/data-catalog';
import { STEPS_ROOT } from '../model/expression-roots';
import { instanceData, type NamedReference } from '../model/instance-data';
import type { ProcessIssue } from '../model/issues';
import type { DataPick } from '../model/pinned-keys';
import { outputPorts } from '../model/ports';
import { canRepeat } from '../model/repeated-steps';
import {
  NEW_REPETITION,
  type RepetitionEdit,
  type StepRepetition,
} from '../model/repetition';
import type { ProcessGraph, ProcessNode } from '../process-graph';
import { blockIssue } from './block-issue';
import { CompletionConditionField } from './completion-condition-field';
import { ReferenceList } from './reference-list';
import { RepetitionModeFields } from './repetition-mode-fields';
import { RepetitionSourceFields } from './repetition-source-fields';

/** Os problemas da repetição inteira, ditos junto da caixa que a liga. */
const STEP_CODES = ['invalid-repetition', 'repetition-exits-connected'];

const EXIT_NAMES = new Intl.ListFormat('pt-BR', { type: 'conjunction' });

const REPEATED_HELP =
  'A etapa segue por uma saída só, depois da última instância. Cada dado dela vira uma lista com uma posição por instância, vazia para quem não respondeu.';

/** O que muda ao ligar a repetição: a etapa perde as saídas com nome, e as conexões delas. */
function offHelp({ type, data }: ProcessNode): string {
  const exits = outputPorts({ type, data }).flatMap(({ label }) =>
    label === undefined ? [] : [`"${label}"`],
  );
  const opens = 'A etapa passa a abrir uma tarefa por instância.';
  if (exits.length === 0) {
    return opens;
  }
  if (exits.length === 1) {
    return `${opens} Ela fica com uma saída só: a saída ${exits[0]} deixa de existir, e a conexão que sai dela é removida.`;
  }
  return `${opens} Ela fica com uma saída só: as saídas ${EXIT_NAMES.format(exits)} deixam de existir, e as conexões que saem delas são removidas.`;
}

interface RepetitionReferencesProps {
  readonly repetition: StepRepetition;
  readonly own: OfferedStep;
}

/** Os nomes que as expressões da etapa ganham com a repetição. */
function RepetitionReferences({
  repetition,
  own,
}: Readonly<RepetitionReferencesProps>) {
  const answers = own.data.map(
    ({ key, label }): NamedReference => ({
      reference: `${STEPS_ROOT}.${own.key}.${key}`,
      meaning: `${label}, de cada instância`,
    }),
  );
  return (
    <details>
      <summary className="small fw-semibold">Dados de cada instância</summary>
      <p className="small text-body-secondary mt-2 mb-0">
        Para o valor inicial dos campos, o assunto, a prioridade, o candidato
        por regra e a condição de conclusão:
      </p>
      <ReferenceList references={instanceData(repetition.source.kind)} />
      <p className="small text-body-secondary mt-2 mb-0">
        Só para a condição de conclusão, as respostas desta etapa:
      </p>
      <ReferenceList references={answers} />
    </details>
  );
}

/** Uma mudança no bloco, com o que o desfazer junta num passo só. */
export interface RepetitionChange {
  readonly patch: Partial<BlockData>;
  readonly typing: string | null;
}

export interface RepetitionFieldsProps {
  readonly node: ProcessNode;
  readonly graph: ProcessGraph;
  /** Os blocos por onde o fluxo passa antes da etapa, com o que cada um oferece. */
  readonly steps: readonly OfferedStep[];
  readonly issues: readonly ProcessIssue[];
  readonly onChange: (change: RepetitionChange) => void;
  /** Avisa a lista escolhida, para o editor fixar as chaves que a expressão passa a citar. */
  readonly onPick: (pick: DataPick) => void;
}

interface RepetitionSettingsProps extends RepetitionFieldsProps {
  readonly repetition: StepRepetition;
}

/** Como a etapa se repete: de onde vêm as instâncias, como abrem e quando a etapa pode terminar antes. */
function RepetitionSettings({
  node,
  graph,
  steps,
  issues,
  repetition,
  onChange,
  onPick,
}: Readonly<RepetitionSettingsProps>) {
  const own = offeredSteps({ graph }).find((step) => step.nodeId === node.id);
  function edit({ repetition: next, key, typing }: RepetitionEdit) {
    const pinned = key === undefined ? {} : { key };
    onChange({ patch: { repetition: next, ...pinned }, typing });
  }
  const shared = { node, repetition, issues, onEdit: edit };
  return (
    <>
      <RepetitionSourceFields {...shared} steps={steps} onPick={onPick} />
      <RepetitionModeFields {...shared} nodeId={node.id} />
      {own === undefined ? null : (
        <>
          <CompletionConditionField
            node={node}
            repetition={repetition}
            own={own}
            issue={blockIssue({
              issues,
              code: 'repetition-condition-expression',
              nodeId: node.id,
            })}
            onEdit={edit}
          />
          <RepetitionReferences repetition={repetition} own={own} />
        </>
      )}
    </>
  );
}

/** "Repetir esta etapa": a tarefa de pessoa ou a aprovação que abre uma tarefa por instância. */
export function RepetitionFields(props: Readonly<RepetitionFieldsProps>) {
  const { node, issues, onChange } = props;
  const toggleId = useId();
  const helpId = useId();
  if (!canRepeat(kindOf(node))) {
    return null;
  }
  const { repetition } = node.data;
  const problems = STEP_CODES.flatMap(
    (code) => blockIssue({ issues, code, nodeId: node.id }) ?? [],
  );
  return (
    <fieldset className="mb-3">
      <legend className="fs-6">Repetição</legend>
      <CheckField
        id={toggleId}
        label={FIELD_LABEL.repetition}
        describedBy={helpId}
        checked={repetition !== undefined}
        onChange={(checked) =>
          onChange({
            patch: { repetition: checked ? NEW_REPETITION : undefined },
            typing: null,
          })
        }
      />
      <p id={helpId} className="form-text">
        {repetition === undefined ? offHelp(node) : REPEATED_HELP}
      </p>
      {problems.map((issue) => (
        <p key={issue.key} role="alert" className="small text-danger mb-2">
          {issue.message}
        </p>
      ))}
      {repetition === undefined ? null : (
        <RepetitionSettings {...props} repetition={repetition} />
      )}
    </fieldset>
  );
}
