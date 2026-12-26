import { CFormInput, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import { FIELD_LABEL } from '../model/conversion';
import type { OfferedStep } from '../model/data-catalog';
import {
  isConcurrency,
  MAX_CONCURRENCY,
  MIN_CONCURRENCY,
} from '../model/fields';
import type { ProcessIssue } from '../model/issues';
import { type ListSource, listSources } from '../model/list-sources';
import type { DataPick } from '../model/pinned-keys';
import type { ProcessGraph, ProcessNode } from '../process-graph';
import type { Update } from './field-controls';

/** Problemas da fonte que a validação do `process` aponta no bloco (`<código>:<bloco>`). */
const SOURCE_ISSUE_CODES: readonly string[] = [
  'missing-for-each-source',
  'for-each-source-not-list',
];
const NO_SOURCE = '';
const SOURCE_HELP =
  'Um item é aberto para cada valor da lista, na ordem dela; a lista vem de um campo de lista de valores de uma etapa anterior.';
const NO_LIST_HELP =
  'Nenhuma etapa anterior tem um campo de lista de valores. Acrescente um antes de escolher a lista.';
const CONCURRENCY_HELP =
  'Quantos itens ficam abertos ao mesmo tempo; quando um termina, o seguinte da lista abre.';
const CONCURRENCY_PROBLEM = `O número de itens ao mesmo tempo precisa ser um número inteiro de ${MIN_CONCURRENCY} a ${MAX_CONCURRENCY}.`;

interface SourceIssueParams {
  readonly issues: readonly ProcessIssue[];
  readonly nodeId: string;
}

function sourceIssue({
  issues,
  nodeId,
}: SourceIssueParams): ProcessIssue | undefined {
  const keys = new Set(SOURCE_ISSUE_CODES.map((code) => `${code}:${nodeId}`));
  return issues.find((issue) => keys.has(issue.key));
}

/** O número digitado; vazio ou ilegível, o "para cada" fica sem teto, e a validação do processo aponta. */
export function concurrencyOf(text: string): number | undefined {
  const trimmed = text.trim();
  if (trimmed === '') {
    return undefined;
  }
  const amount = Number(trimmed);
  return Number.isFinite(amount) ? amount : undefined;
}

function pickOf(source: ListSource): DataPick {
  return {
    nodeId: source.nodeId,
    stepKey: source.stepKey,
    dataKey: source.dataKey,
    fieldId: source.fieldId,
  };
}

interface SourceSelectProps {
  readonly nodeId: string;
  readonly current: string;
  readonly sources: readonly ListSource[];
  readonly issues: readonly ProcessIssue[];
  readonly onChoose: (source: ListSource) => void;
}

/**
 * A lista que o "para cada" percorre, escolhida entre os campos de lista das etapas anteriores. O caminho gravado que
 * não está entre eles (a etapa saiu do caminho, o campo mudou de tipo) continua como opção, para não sumir da tela.
 */
function SourceSelect({
  nodeId,
  current,
  sources,
  issues,
  onChoose,
}: Readonly<SourceSelectProps>) {
  const id = useId();
  const issue = sourceIssue({ issues, nodeId });
  const known = sources.some((source) => source.path === current);
  const help = sources.length === 0 ? NO_LIST_HELP : SOURCE_HELP;
  return (
    <CFormSelect
      id={id}
      label={FIELD_LABEL.source}
      className="mb-3"
      required
      text={help}
      invalid={issue !== undefined}
      feedbackInvalid={issue?.message}
      value={current}
      onChange={(event) => {
        const chosen = sources.find(
          (source) => source.path === event.target.value,
        );
        if (chosen) {
          onChoose(chosen);
        }
      }}
    >
      {current === NO_SOURCE ? (
        <option value={NO_SOURCE}>Escolha a lista</option>
      ) : null}
      {current !== NO_SOURCE && !known ? (
        <option value={current}>{current}</option>
      ) : null}
      {sources.map((source) => (
        <option key={source.path} value={source.path}>
          {source.label}
        </option>
      ))}
    </CFormSelect>
  );
}

interface ConcurrencyFieldProps {
  readonly value: number | undefined;
  readonly onChange: (maxConcurrency: number | undefined) => void;
}

/**
 * O teto de itens abertos ao mesmo tempo: um inteiro de 1 a 100. O valor fora disso fica no rascunho como foi
 * digitado, com o aviso no campo, e a publicação o recusa.
 */
function ConcurrencyField({
  value,
  onChange,
}: Readonly<ConcurrencyFieldProps>) {
  const id = useId();
  const valid = isConcurrency(value);
  return (
    <CFormInput
      id={id}
      type="number"
      label={FIELD_LABEL.maxConcurrency}
      className="mb-3"
      min={MIN_CONCURRENCY}
      max={MAX_CONCURRENCY}
      step={1}
      required
      text={CONCURRENCY_HELP}
      invalid={!valid}
      feedbackInvalid={valid ? undefined : CONCURRENCY_PROBLEM}
      value={value === undefined ? '' : String(value)}
      onChange={(event) => onChange(concurrencyOf(event.target.value))}
    />
  );
}

export interface ForEachFieldsProps {
  readonly node: ProcessNode;
  readonly graph: ProcessGraph;
  /** Os blocos por onde o fluxo passa antes do "para cada", com o que cada um oferece. */
  readonly steps: readonly OfferedStep[];
  readonly issues: readonly ProcessIssue[];
  readonly update: Update;
  /** Avisa a lista escolhida, para o editor fixar as chaves que o caminho passa a citar. */
  readonly onPick: (pick: DataPick) => void;
}

/** A lista de origem e o teto de itens ao mesmo tempo do "para cada". */
export function ForEachFields({
  node,
  graph,
  steps,
  issues,
  update,
  onPick,
}: Readonly<ForEachFieldsProps>) {
  const sources = listSources({ graph, steps });
  return (
    <>
      <SourceSelect
        nodeId={node.id}
        current={node.data.source?.trim() ?? NO_SOURCE}
        sources={sources}
        issues={issues}
        onChoose={(source) => {
          update({ source: source.path });
          onPick(pickOf(source));
        }}
      />
      <ConcurrencyField
        value={node.data.maxConcurrency}
        onChange={(maxConcurrency) => update({ maxConcurrency })}
      />
    </>
  );
}
