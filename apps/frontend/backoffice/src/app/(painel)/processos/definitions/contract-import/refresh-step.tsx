'use client';

import { CFormCheck, CFormSelect } from '@coreui/react';
import { type ReactNode, useId } from 'react';

import type {
  ComparedOperation,
  ContractComparison,
  KeyedOperation,
} from '../../model/contract-compare';
import { SELECTION_LIMIT } from './contract-proposal';

export interface RefreshChoices {
  /** As operações que passam a ter o conteúdo do arquivo. */
  readonly marked: ReadonlySet<string>;
  /** A chave nova ligada à antiga. */
  readonly links: ReadonlyMap<string, string>;
}

interface MarkProps {
  readonly operation: KeyedOperation;
  readonly description?: string;
  readonly choices: RefreshChoices;
  readonly onChoose: (choices: RefreshChoices) => void;
}

function toggled(choices: RefreshChoices, sourceKey: string): RefreshChoices {
  const marked = new Set(choices.marked);
  const links = new Map(choices.links);
  if (marked.delete(sourceKey)) {
    links.delete(sourceKey);
  } else {
    marked.add(sourceKey);
  }
  return { marked, links };
}

function OperationMark({
  operation,
  description,
  choices,
  onChoose,
}: Readonly<MarkProps>) {
  const id = useId();
  const checked = choices.marked.has(operation.sourceKey);
  return (
    <>
      <CFormCheck
        id={id}
        label={operation.name}
        aria-describedby={description ? `${id}-changes` : undefined}
        checked={checked}
        disabled={!checked && choices.marked.size >= SELECTION_LIMIT}
        onChange={() => onChoose(toggled(choices, operation.sourceKey))}
      />
      {description ? (
        <span
          id={`${id}-changes`}
          className="d-block small text-body-secondary ms-4"
        >
          {description}
        </span>
      ) : null}
    </>
  );
}

interface LinkFieldProps {
  readonly operation: KeyedOperation;
  readonly gone: readonly KeyedOperation[];
  readonly choices: RefreshChoices;
  readonly onChoose: (choices: RefreshChoices) => void;
}

/** A operação que o serviço renomeou: a nova é ligada à antiga, e o id da antiga fica. */
function LinkField({
  operation,
  gone,
  choices,
  onChoose,
}: Readonly<LinkFieldProps>) {
  const id = useId();
  const { sourceKey } = operation;
  const taken = new Set(
    [...choices.links]
      .filter(([key]) => key !== sourceKey)
      .map(([, old]) => old),
  );

  function link(old: string) {
    const links = new Map(choices.links);
    const marked = new Set(choices.marked);
    if (old === '') {
      links.delete(sourceKey);
    } else {
      links.set(sourceKey, old);
      marked.add(sourceKey);
    }
    onChoose({ marked, links });
  }

  return (
    <CFormSelect
      id={id}
      size="sm"
      className="ms-4 w-auto"
      aria-label={`Operação que ${operation.name} substitui`}
      value={choices.links.get(sourceKey) ?? ''}
      onChange={(event) => link(event.target.value)}
    >
      <option value="">É uma operação nova</option>
      {gone
        .filter((old) => !taken.has(old.sourceKey))
        .map((old) => (
          <option key={old.sourceKey} value={old.sourceKey}>
            {`Substitui ${old.name}`}
          </option>
        ))}
    </CFormSelect>
  );
}

interface GroupProps<T extends KeyedOperation> {
  readonly title: string;
  readonly operations: readonly T[];
  readonly children: (operation: T) => ReactNode;
}

function Group<T extends KeyedOperation>({
  title,
  operations,
  children,
}: Readonly<GroupProps<T>>) {
  const id = useId();
  if (operations.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={id} className="mb-3">
      <h3 id={id} className="h6">
        {title}
      </h3>
      <ul className="list-unstyled mb-0">
        {operations.map((operation) => (
          <li key={operation.sourceKey} className="mb-1">
            {children(operation)}
          </li>
        ))}
      </ul>
    </section>
  );
}

function changesText({ changes }: ComparedOperation): string {
  return `Mudou: ${changes.join(', ')}`;
}

export interface RefreshStepProps {
  readonly comparison: ContractComparison;
  readonly choices: RefreshChoices;
  readonly onChoose: (choices: RefreshChoices) => void;
}

/** O que mudou no arquivo novo, em grupos, e o que passa a valer no processo. */
export function RefreshStep({
  comparison,
  choices,
  onChoose,
}: Readonly<RefreshStepProps>) {
  const { equal, changed, added, gone, refused } = comparison;
  const mark = { choices, onChoose };
  return (
    <>
      <Group title="Mudadas" operations={changed}>
        {(operation) => (
          <OperationMark
            {...mark}
            operation={operation}
            description={changesText(operation)}
          />
        )}
      </Group>
      <Group title="Novas" operations={added}>
        {(operation) => (
          <>
            <OperationMark {...mark} operation={operation} />
            {gone.length > 0 ? (
              <LinkField {...mark} operation={operation} gone={gone} />
            ) : null}
          </>
        )}
      </Group>
      <Group title="Sumiram do arquivo" operations={gone}>
        {({ name }) => `${name}: fica no processo, marcada`}
      </Group>
      <Group title="Não podem ser importadas" operations={refused}>
        {({ name, refusal }) => `${name}: ${refusal}`}
      </Group>
      <Group title="Iguais" operations={equal}>
        {({ name }) => name}
      </Group>
    </>
  );
}
