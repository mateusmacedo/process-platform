import type { ReactNode } from 'react';

import type {
  ExplanationDatum,
  ExplanationReference,
  ExplanationRule,
  ExplanationStatement,
  ExplanationWaiting,
  StatementKind,
} from '@/shared/api/explanation-contract';
import type { ClosingCause } from '@/shared/api/run-contract';
import {
  entryName,
  useWorkspaceDirectory,
} from '@/shared/process/workspace-directory';

const TITLES: Readonly<Record<StatementKind, string>> = {
  card: 'Cartão',
  start: 'Execução iniciada',
  decision: 'Decisão',
  step_completed: 'Etapa concluída',
  waiting: 'Em espera',
  closing: 'Execução encerrada',
};

const CLOSING_CAUSES: ReadonlyMap<string, string> = new Map<
  ClosingCause,
  string
>([
  ['completed', 'o processo chegou ao fim.'],
  ['cancelled', 'a execução foi cancelada.'],
  ['failed', 'a execução falhou.'],
  ['migrated', 'o cartão passou para outra versão do processo.'],
]);

const REFERENCE_NAMES: Readonly<Record<ExplanationReference['kind'], string>> =
  {
    card: 'Cartão',
    run: 'Execução',
    version: 'Versão',
    event: 'Evento',
    activation: 'Ativação',
    task: 'Tarefa',
  };

function valueText(value: unknown): string {
  if (value === undefined || value === null) {
    return 'sem valor';
  }
  if (typeof value === 'boolean') {
    return value ? 'sim' : 'não';
  }
  if (typeof value === 'number') {
    return value.toLocaleString('pt-BR');
  }
  if (typeof value === 'string') {
    return value;
  }
  return JSON.stringify(value);
}

interface GroupProps {
  readonly title: string;
  readonly children: ReactNode;
}

function Group({ title, children }: Readonly<GroupProps>) {
  return (
    <fieldset className="mb-1">
      <legend className="small fw-semibold mb-0">{title}</legend>
      {children}
    </fieldset>
  );
}

interface DataProps {
  readonly data: readonly ExplanationDatum[];
}

function RecordedData({ data }: Readonly<DataProps>) {
  return (
    <Group title="Valor registrado">
      <div>
        {data.map((datum) => (
          <div key={`${datum.step}/${datum.key}`}>
            {datum.label ?? datum.key}: {valueText(datum.value)}
            {datum.lastRecord ? ' (último registro)' : ''}
          </div>
        ))}
      </div>
    </Group>
  );
}

interface RuleProps {
  readonly rule: ExplanationRule;
  readonly version?: number;
}

function RecordedRule({ rule, version }: Readonly<RuleProps>) {
  const title = version ? `Regra da versão ${version}` : 'Regra';
  return (
    <Group title={title}>
      {rule.mode === 'manual' ? (
        <p className="mb-0">Escolha de uma pessoa.</p>
      ) : null}
      <div>
        {rule.exits.map((exit) => (
          <div key={exit.id}>
            {exit.name}
            {exit.isDefault ? ' (saída padrão)' : ''}
            {exit.condition ? (
              <>
                {': '}
                <code>{exit.condition}</code>
              </>
            ) : null}
          </div>
        ))}
      </div>
    </Group>
  );
}

interface WaitingProps {
  readonly waiting: ExplanationWaiting;
}

function Waiting({ waiting }: Readonly<WaitingProps>) {
  const reading = useWorkspaceDirectory();

  function nameOf(id: string): string {
    if (reading.kind !== 'ready') {
      return id;
    }
    const { people, roles, groups } = reading.directory;
    const entries = [...people, ...roles, ...groups];
    return entryName({ entries, id }) ?? id;
  }

  const candidates = waiting.candidates ?? [];
  return (
    <div className="mb-1">
      {waiting.eligible === undefined ? null : (
        <div>
          {waiting.eligible
            ? 'Você pode responder hoje.'
            : 'Você não pode responder hoje.'}
        </div>
      )}
      {candidates.length > 0 ? (
        <div>
          Registrados na abertura:{' '}
          {candidates.map((candidate) => nameOf(candidate.id)).join(', ')}
        </div>
      ) : null}
      {waiting.claimedBy ? (
        <div>Assumida por {nameOf(waiting.claimedBy)}</div>
      ) : null}
    </div>
  );
}

interface StatementItemProps {
  readonly statement: ExplanationStatement;
  readonly version?: number;
  readonly columnName?: string;
}

/** Uma afirmação em frase, com o valor, a regra, a saída e as referências em grupos separados. */
export function StatementItem({
  statement,
  version,
  columnName,
}: Readonly<StatementItemProps>) {
  const { kind, stepName, step, rule, data, takenExits, card } = statement;
  const subject = stepName ?? step;
  const exitNames = (takenExits ?? []).map(
    (id) => rule?.exits.find((exit) => exit.id === id)?.name ?? id,
  );
  const closing = CLOSING_CAUSES.get(statement.closingCause ?? '');
  return (
    <li className="mb-2">
      <p className="mb-1">
        {subject ? `${TITLES[kind]}: ${subject}` : TITLES[kind]}
      </p>
      {card ? (
        <p className="mb-1">
          Coluna {columnName ?? card.columnId}
          {card.typeId ? `, tipo ${card.typeId}` : null}
        </p>
      ) : null}
      {data && data.length > 0 ? <RecordedData data={data} /> : null}
      {rule ? <RecordedRule rule={rule} version={version} /> : null}
      {exitNames.length > 0 ? (
        <Group title="Saída tomada">{exitNames.join(', ')}</Group>
      ) : null}
      {statement.waiting ? <Waiting waiting={statement.waiting} /> : null}
      {statement.note ? (
        <p className="mb-1">Observação: {statement.note}</p>
      ) : null}
      {closing === undefined ? null : <p className="mb-1">Causa: {closing}</p>}
      <Group title="Referências">
        <div className="text-body-secondary">
          {statement.references.map((reference) => (
            <div key={`${reference.kind}:${reference.id}`}>
              {REFERENCE_NAMES[reference.kind]} {reference.id}
            </div>
          ))}
        </div>
      </Group>
    </li>
  );
}
