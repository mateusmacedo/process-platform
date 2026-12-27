'use client';

import { CAlert, CFormCheck, CFormInput } from '@coreui/react';
import { useId, useState } from 'react';

import type {
  ContractReading,
  ListedOperation,
} from '@/shared/api/contract-reading-contract';

import { ConnectionField } from './connection-field';
import { SELECTION_LIMIT } from './contract-proposal';

export const POSTMAN_WARNING =
  'O caminho entra no processo como está escrito na coleção. Confira se ele não tem senha nem token.';

interface OperationChoiceProps {
  readonly operation: ListedOperation;
  readonly checked: boolean;
  readonly full: boolean;
  readonly onToggle: (sourceKey: string) => void;
}

function OperationChoice({
  operation,
  checked,
  full,
  onToggle,
}: Readonly<OperationChoiceProps>) {
  const id = useId();
  const { sourceKey, name, summary, refusal } = operation;
  if (refusal !== null) {
    return (
      <li className="mb-2">
        <span className="d-block">{name}</span>
        <span className="d-block small text-body-secondary">{summary}</span>
        <span className="d-block small">{`Não pode ser importada: ${refusal}`}</span>
      </li>
    );
  }
  return (
    <li className="mb-2">
      <CFormCheck
        id={id}
        label={name}
        aria-describedby={`${id}-summary`}
        checked={checked}
        disabled={full && !checked}
        onChange={() => onToggle(sourceKey)}
      />
      <span
        id={`${id}-summary`}
        className="d-block small text-body-secondary ms-4"
      >
        {summary}
      </span>
    </li>
  );
}

export interface OperationsStepProps {
  readonly reading: ContractReading;
  readonly selected: ReadonlySet<string>;
  readonly onSelect: (selected: ReadonlySet<string>) => void;
  readonly connectionId: string | undefined;
  readonly onConnection: (connectionId: string | undefined) => void;
  /** Já há no processo um contrato com o título deste arquivo. */
  readonly repeatedTitle: boolean;
}

function matches(operation: ListedOperation, search: string): boolean {
  const wanted = search.trim().toLocaleLowerCase('pt-BR');
  return `${operation.name} ${operation.summary}`
    .toLocaleLowerCase('pt-BR')
    .includes(wanted);
}

/** As operações do arquivo, a busca e a conexão do serviço. */
export function OperationsStep(props: Readonly<OperationsStepProps>) {
  const { reading, selected, onSelect, repeatedTitle } = props;
  const [search, setSearch] = useState('');
  const id = useId();
  const { source, operations } = reading;
  const shown = operations.filter((operation) => matches(operation, search));
  const full = selected.size >= SELECTION_LIMIT;

  function toggle(sourceKey: string) {
    const next = new Set(selected);
    if (!next.delete(sourceKey)) {
      next.add(sourceKey);
    }
    onSelect(next);
  }

  return (
    <>
      <p className="fw-semibold mb-1">
        {source.version === null
          ? source.title
          : `${source.title} (versão ${source.version})`}
      </p>
      {repeatedTitle ? (
        <CAlert color="info" className="small py-2">
          Já existe um contrato com este título neste processo. Importar cria
          outro contrato.
        </CAlert>
      ) : null}
      {source.format === 'postman' ? (
        <CAlert color="warning" className="small py-2">
          {POSTMAN_WARNING}
        </CAlert>
      ) : null}
      <CFormInput
        id={`${id}-search`}
        type="search"
        label="Buscar operação"
        className="mb-2"
        value={search}
        onChange={(event) => setSearch(event.target.value)}
      />
      <output className="d-block small text-body-secondary">
        {`${selected.size} de ${SELECTION_LIMIT} escolhidas`}
      </output>
      {shown.length === 0 ? (
        <p className="small">Nenhuma operação com esse texto.</p>
      ) : null}
      <fieldset>
        <legend className="visually-hidden">Operações</legend>
        <ul className="list-unstyled">
          {shown.map((operation) => (
            <OperationChoice
              key={operation.sourceKey}
              operation={operation}
              checked={selected.has(operation.sourceKey)}
              full={full}
              onToggle={toggle}
            />
          ))}
        </ul>
      </fieldset>
      <ConnectionField
        value={props.connectionId}
        onChange={props.onConnection}
      />
    </>
  );
}
