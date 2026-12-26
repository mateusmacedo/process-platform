import { CButton, CFormSelect } from '@coreui/react';
import { useId } from 'react';
import { knownOption } from '@/shared/process/stored-values';
import { candidateOptionsOf } from '@/shared/process/task-candidates-draft';
import {
  CANDIDATE_KIND_LABELS,
  type NamedCandidateKind,
} from '@/shared/process/task-candidates-text';
import {
  type DirectoryEntry,
  useWorkspaceDirectory,
} from '@/shared/process/workspace-directory';
import { STARTED_BY } from '../model/expression-roots';
import type { ProcessIssue } from '../model/issues';
import {
  type CandidateRule,
  type PlacedRule,
  type RuleSource,
  type RuleUnit,
  ruleSource,
  ruleUnit,
  withKind,
  withSource,
  withUnit,
} from '../model/step-candidates';
import { ExpressionInput, itemIssue } from './expression-input';

const KINDS: readonly NamedCandidateKind[] = [
  'position',
  'group',
  'role',
  'unit',
  'person',
];

const SOURCES: readonly RuleSource[] = ['listed', 'expression'];

const SOURCE_LABEL: Readonly<Record<RuleSource, string>> = {
  listed: 'Escolher na lista do espaço',
  expression: 'Calcular por expressão',
};

const UNITS: readonly RuleUnit[] = ['starter', 'person', 'any'];

const UNIT_LABEL: Readonly<Record<RuleUnit, string>> = {
  starter: 'Da unidade de quem iniciou a execução',
  person: 'Da unidade de outra pessoa',
  any: 'De qualquer unidade',
};

/** NOTE: a escolha na lista, de qualquer unidade, é uma caixa das listas do espaço, e não uma regra. */
function unitsOf(source: RuleSource): readonly RuleUnit[] {
  return source === 'expression'
    ? UNITS
    : UNITS.filter((unit) => unit !== 'any');
}

function expressionPlaceholder(kind: NamedCandidateKind): string {
  return kind === 'person'
    ? 'Por exemplo: etapas.pedido.email_do_comprador'
    : 'Por exemplo: etapas.pedido.area';
}

interface RuleSelectProps<T extends string> {
  readonly label: string;
  readonly value: T;
  readonly options: readonly T[];
  readonly labelOf: (option: T) => string;
  readonly text?: string;
  readonly onChoose: (option: T) => void;
}

function RuleSelect<T extends string>({
  label,
  value,
  options,
  labelOf,
  text,
  onChoose,
}: Readonly<RuleSelectProps<T>>) {
  const id = useId();
  return (
    <CFormSelect
      id={id}
      size="sm"
      className="mb-1"
      label={label}
      text={text}
      value={value}
      onChange={(event) => {
        const chosen = knownOption({ value: event.target.value, options });
        if (chosen !== undefined) {
          onChoose(chosen);
        }
      }}
    >
      {options.map((option) => (
        <option key={option} value={option}>
          {labelOf(option)}
        </option>
      ))}
    </CFormSelect>
  );
}

interface ListedChoiceProps {
  readonly rule: CandidateRule;
  readonly onChoose: (id: string) => void;
}

const NO_ENTRIES: readonly DirectoryEntry[] = [];

/** Quem é, entre o que a lista do espaço tem do tipo; a falha da leitura já aparece nas listas, acima das regras. */
function ListedChoice({ rule, onChoose }: Readonly<ListedChoiceProps>) {
  const id = useId();
  const reading = useWorkspaceDirectory();
  const { kind } = rule;
  const entries =
    reading.kind === 'ready'
      ? candidateOptionsOf({
          directory: reading.directory,
          kind,
          current: rule.id === undefined ? [] : [{ kind, id: rule.id }],
        })
      : NO_ENTRIES;
  const { singular } = CANDIDATE_KIND_LABELS[kind];
  return (
    <CFormSelect
      id={id}
      size="sm"
      className="mb-1"
      label={singular}
      value={rule.id ?? ''}
      disabled={reading.kind !== 'ready'}
      onChange={(event) => onChoose(event.target.value)}
    >
      <option value="" disabled>
        Escolha na lista
      </option>
      {entries.map((entry) => (
        <option key={entry.id} value={entry.id}>
          {entry.name}
        </option>
      ))}
    </CFormSelect>
  );
}

export interface CandidateRuleFieldsProps {
  readonly nodeId: string;
  readonly placed: PlacedRule;
  readonly issues: readonly ProcessIssue[];
  readonly onChange: (rule: CandidateRule) => void;
  readonly onRemove: () => void;
}

/** Uma regra: o tipo, como ela diz quem é e de qual unidade a pessoa precisa ser. */
export function CandidateRuleFields({
  nodeId,
  placed,
  issues,
  onChange,
  onRemove,
}: Readonly<CandidateRuleFieldsProps>) {
  const { position, rule } = placed;
  const source = ruleSource(rule);
  const unit = ruleUnit(rule);
  const itemId = String(position);
  const name = `${position}º candidato`;
  return (
    <fieldset className="border rounded px-3 py-2 mb-2">
      <legend className="fs-6 float-none w-auto mb-0">{name}</legend>
      <RuleSelect
        label="Tipo"
        value={rule.kind}
        options={KINDS}
        labelOf={(kind) => CANDIDATE_KIND_LABELS[kind].singular}
        onChoose={(kind) => onChange(withKind(rule, kind))}
      />
      <RuleSelect
        label="Quem é"
        value={source}
        options={SOURCES}
        labelOf={(option) => SOURCE_LABEL[option]}
        onChoose={(chosen) => onChange(withSource(rule, chosen))}
      />
      {source === 'listed' ? (
        <ListedChoice
          rule={rule}
          onChoose={(id) => onChange({ ...rule, id })}
        />
      ) : (
        <ExpressionInput
          name={`Expressão do ${name}`}
          label="Expressão"
          value={rule.expression ?? ''}
          placeholder={expressionPlaceholder(rule.kind)}
          issue={itemIssue({
            issues,
            codes: ['candidate-expression'],
            nodeId,
            itemId,
          })}
          onChange={(expression) => onChange({ ...rule, expression })}
        />
      )}
      <RuleSelect
        label="Quem vale"
        value={unit}
        options={unitsOf(source)}
        labelOf={(option) => UNIT_LABEL[option]}
        onChoose={(chosen) => onChange(withUnit(rule, chosen))}
      />
      {unit === 'person' ? (
        <ExpressionInput
          name={`Pessoa da unidade do ${name}`}
          label="Expressão que diz a pessoa"
          value={rule.sameUnitAs ?? ''}
          placeholder="Por exemplo: etapas.pedido.solicitante"
          issue={itemIssue({
            issues,
            codes: ['candidate-unit'],
            nodeId,
            itemId,
          })}
          onChange={(sameUnitAs) => onChange({ ...rule, sameUnitAs })}
        />
      ) : null}
      <CButton
        type="button"
        color="secondary"
        variant="ghost"
        size="sm"
        aria-label={`Remover o ${name}`}
        onClick={onRemove}
      >
        Remover
      </CButton>
    </fieldset>
  );
}

/** O que as expressões das regras aceitam; aparece uma vez, com a primeira regra. */
export const RULES_HELP = `A execução procura quem é quando a tarefa abre. A expressão dá um texto ou uma lista de textos: o nome ou o id; na pessoa, o e-mail ou o id. ${STARTED_BY} é quem iniciou a execução.`;
