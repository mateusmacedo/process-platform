'use client';

import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import { PanelLink } from '@/shared/ui/panel-link';

import { useActivityChoicesContext } from '../../activity-choices-context';
import { CONNECTIONS_HREF } from '../../properties/activity-connection-select';

export interface ConnectionFieldProps {
  readonly value: string | undefined;
  readonly disabled?: boolean;
  readonly onChange: (connectionId: string | undefined) => void;
}

/** A conexão do serviço, entre as conexões HTTP do espaço de trabalho; HTTP e SOAP usam o mesmo tipo. */
export function ConnectionField({
  value,
  disabled,
  onChange,
}: Readonly<ConnectionFieldProps>) {
  const id = useId();
  const { connections } = useActivityChoicesContext();
  if (connections.kind !== 'ready') {
    return (
      <output className="d-block small text-body-secondary mb-3">
        {connections.kind === 'loading'
          ? 'Lendo as conexões…'
          : connections.message}
      </output>
    );
  }
  const http = connections.value.filter(({ type }) => type === 'http');
  const unlisted =
    value !== undefined &&
    !http.some(({ connectionId }) => connectionId === value);
  return (
    <div className="mb-3">
      <CFormSelect
        id={id}
        label="Conexão do serviço"
        value={value ?? ''}
        disabled={disabled}
        onChange={(event) => onChange(event.target.value || undefined)}
      >
        <option value="">Sem conexão</option>
        {unlisted ? <option value={value}>{value}</option> : null}
        {http.map(({ connectionId, name }) => (
          <option key={connectionId} value={connectionId}>
            {name}
          </option>
        ))}
      </CFormSelect>
      {http.length === 0 ? (
        <p className="small mb-0 mt-1">
          Nenhuma conexão HTTP neste espaço.{' '}
          <PanelLink href={CONNECTIONS_HREF}>Criar conexão</PanelLink>
        </p>
      ) : null}
    </div>
  );
}
