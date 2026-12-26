import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type { OfferedStep } from '../model/data-catalog';
import type { ProcessIssue } from '../model/issues';
import type { DataPick } from '../model/pinned-keys';
import {
  isRepetitionSourceKind,
  type RepetitionEdit,
  type RepetitionSourceKind,
  type StepRepetition,
  withSourceExpression,
  withSourceKind,
} from '../model/repetition';
import {
  hasComputedCandidate,
  hasSharedCandidate,
} from '../model/repetition-candidates';
import { repetitionSources } from '../model/repetition-sources';
import type { ProcessNode } from '../process-graph';
import { blockIssue, ExpressionInput } from './expression-input';
import type { ChoiceOption } from './field-controls';

const SOURCES: readonly ChoiceOption<RepetitionSourceKind>[] = [
  { value: 'list', label: 'Por item de uma lista' },
  { value: 'count', label: 'Por número' },
  { value: 'candidates', label: 'Uma por candidato' },
];

const SOURCE_HELP: Readonly<Record<RepetitionSourceKind, string>> = {
  list: 'Abre uma instância para cada item da lista, na ordem dela: um valor de uma lista ou uma linha de um grupo.',
  count: 'Abre quantas instâncias a expressão disser, de 0 a 100.',
  candidates:
    'Abre uma instância para cada candidato de "Quem pode assumir", e só ele a recebe.',
};

/** Os problemas dos candidatos que a repetição por candidato aponta, no serviço. */
const CANDIDATE_CODES = [
  'repetition-without-candidates',
  'repetition-with-computed-candidates',
];

const EXPRESSION_CODES = [
  'empty-repetition-source',
  'repetition-source-expression',
];

const COMPUTED_CANDIDATE =
  'A repetição por candidato só aceita candidato escolhido nas listas. Para um candidato por regra, repita por item de uma lista.';

const SHARED_CANDIDATE =
  'Um dos candidatos é um papel, um grupo, um cargo ou uma unidade: a mesma pessoa pode assumir mais de uma instância. Para cada pessoa responder uma vez, use "Uma por candidato".';

/** Escrever a expressão em vez de escolher uma lista sugerida. */
const WRITTEN = '';

type ExpressionKind = Exclude<RepetitionSourceKind, 'candidates'>;

interface ExpressionText {
  readonly label: string;
  readonly placeholder: string;
}

const EXPRESSION_TEXT: Readonly<Record<ExpressionKind, ExpressionText>> = {
  list: {
    label: 'Lista dos itens',
    placeholder: 'Por exemplo: etapas.<bloco>.<lista>',
  },
  count: { label: 'Número de instâncias', placeholder: 'Por exemplo: 3' },
};

export interface RepetitionSourceFieldsProps {
  readonly node: ProcessNode;
  readonly repetition: StepRepetition;
  /** Os blocos por onde o fluxo passa antes da etapa, com o que cada um oferece. */
  readonly steps: readonly OfferedStep[];
  readonly issues: readonly ProcessIssue[];
  readonly onEdit: (edit: RepetitionEdit) => void;
  /** Avisa a lista escolhida, para o editor fixar as chaves que a expressão passa a citar. */
  readonly onPick: (pick: DataPick) => void;
}

/** De onde vêm as instâncias. */
function SourceKindSelect({
  node,
  repetition,
  issues,
  onEdit,
}: Readonly<Omit<RepetitionSourceFieldsProps, 'steps' | 'onPick'>>) {
  const id = useId();
  const { kind } = repetition.source;
  const { candidates } = node.data;
  const computed = kind === 'candidates' && hasComputedCandidate(candidates);
  const found = blockIssue({
    issues,
    codes: CANDIDATE_CODES,
    nodeId: node.id,
  });
  const problem = computed ? COMPUTED_CANDIDATE : found?.message;
  return (
    <>
      <CFormSelect
        id={id}
        label="Quantas instâncias"
        text={SOURCE_HELP[kind]}
        invalid={problem !== undefined}
        feedbackInvalid={problem}
        value={kind}
        onChange={(event) => {
          const chosen = event.target.value;
          if (isRepetitionSourceKind(chosen)) {
            onEdit({
              repetition: withSourceKind(repetition, chosen),
              typing: null,
            });
          }
        }}
      >
        {SOURCES.map(({ value, label }) => (
          <option key={value} value={value}>
            {label}
          </option>
        ))}
      </CFormSelect>
      {kind === 'count' && hasSharedCandidate(candidates) ? (
        <output className="d-block small text-warning-emphasis mt-1">
          {SHARED_CANDIDATE}
        </output>
      ) : null}
    </>
  );
}

/** As listas que as etapas anteriores oferecem, para quem não quer escrever o caminho. */
function SuggestedListSelect({
  repetition,
  steps,
  onEdit,
  onPick,
}: Readonly<Omit<RepetitionSourceFieldsProps, 'node' | 'issues'>>) {
  const id = useId();
  const sources = repetitionSources(steps);
  const current = repetition.source.expression?.trim();
  const known = sources.find(({ path }) => path === current);
  if (sources.length === 0) {
    return null;
  }
  return (
    <CFormSelect
      id={id}
      className="mt-2"
      label="Lista de uma etapa anterior"
      value={known?.path ?? WRITTEN}
      onChange={(event) => {
        const { value } = event.target;
        const chosen = sources.find(({ path }) => path === value);
        onEdit({
          repetition: withSourceExpression(repetition, value),
          typing: null,
        });
        if (chosen !== undefined) {
          onPick(chosen);
        }
      }}
    >
      <option value={WRITTEN}>Escrever a expressão</option>
      {sources.map(({ path, label }) => (
        <option key={path} value={path}>
          {label}
        </option>
      ))}
    </CFormSelect>
  );
}

/** De onde vêm as instâncias da etapa que se repete e, na lista e no número, a expressão que as dá. */
export function RepetitionSourceFields(
  props: Readonly<RepetitionSourceFieldsProps>,
) {
  const { node, repetition, issues, onEdit } = props;
  const { kind, expression = '' } = repetition.source;
  return (
    <div className="mb-3">
      <SourceKindSelect {...props} />
      {kind === 'list' ? <SuggestedListSelect {...props} /> : null}
      {kind === 'candidates' ? null : (
        <ExpressionInput
          name={EXPRESSION_TEXT[kind].label}
          label={EXPRESSION_TEXT[kind].label}
          placeholder={EXPRESSION_TEXT[kind].placeholder}
          value={expression}
          issue={blockIssue({
            issues,
            codes: EXPRESSION_CODES,
            nodeId: node.id,
          })}
          onChange={(text) =>
            onEdit({
              repetition: withSourceExpression(repetition, text),
              typing: 'repetition-source',
            })
          }
        />
      )}
    </div>
  );
}
