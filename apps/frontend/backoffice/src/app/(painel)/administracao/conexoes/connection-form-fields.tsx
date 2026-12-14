'use client';

import { CFormLabel, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import {
  CONNECTION_CAPACITY_MAX,
  CONNECTION_CAPACITY_MIN,
  CONNECTION_DOMAINS_MAX,
  CONNECTION_NAME_MAX_LENGTH,
  CONNECTION_RATE_MAX,
  CONNECTION_RATE_MIN,
  type ConnectionType,
} from '@/shared/api/connection-contract';

import type {
  ConnectionDraft,
  DraftField,
  DraftProblems,
} from './connection-draft';
import { TextAreaField, TextField } from './connection-form-inputs';

export const CONNECTION_TYPE_LABELS: Readonly<Record<ConnectionType, string>> =
  {
    http: 'HTTP',
    email: 'E-mail',
  };

export interface ConnectionFormFieldsProps {
  readonly draft: ConnectionDraft;
  readonly problems: DraftProblems;
  /** Edição: o tipo já está definido e não muda. */
  readonly editing: boolean;
  /** Edição de uma conexão que já guarda um segredo. */
  readonly secretConfigured: boolean;
  readonly onChange: (field: DraftField, value: string) => void;
}

interface TypeFieldProps {
  readonly value: ConnectionType;
  readonly locked: boolean;
  readonly onChange: (value: string) => void;
}

function TypeField({ value, locked, onChange }: Readonly<TypeFieldProps>) {
  const id = useId();
  return (
    <div className="mb-3">
      <CFormLabel htmlFor={id}>Tipo</CFormLabel>
      <CFormSelect
        disabled={locked}
        id={id}
        onChange={(event) => onChange(event.target.value)}
        value={value}
      >
        <option value="http">{CONNECTION_TYPE_LABELS.http}</option>
        <option value="email">{CONNECTION_TYPE_LABELS.email}</option>
      </CFormSelect>
      {locked && (
        <div className="form-text">
          O tipo não muda depois que a conexão é criada.
        </div>
      )}
    </div>
  );
}

const HTTP_DESTINATION = {
  label: 'URL de destino',
  help: 'O endereço completo que as chamadas alcançam, como https://api.exemplo.com.',
  placeholder: 'https://api.exemplo.com',
};

const EMAIL_DESTINATION = {
  label: 'Endereço para respostas',
  help: 'O endereço que recebe as respostas das mensagens. O e-mail sai sempre com o remetente da plataforma.',
  placeholder: 'respostas@exemplo.com',
};

const RECIPIENT_DOMAINS_HELP = `Um domínio por linha, até ${CONNECTION_DOMAINS_MAX}, como exemplo.com; subdomínios não entram. Vazio aceita qualquer destinatário.`;

const AUTH_HEADER_HELP =
  'Opcional, mas vai junto com o segredo. O nome do cabeçalho que leva o segredo, como Authorization.';

const AUTH_HEADER_REMOVAL_HELP =
  'Apagar o cabeçalho e deixar o segredo vazio remove o segredo configurado.';

function authHeaderHelp(secretConfigured: boolean): string {
  return secretConfigured
    ? `${AUTH_HEADER_HELP} ${AUTH_HEADER_REMOVAL_HELP}`
    : AUTH_HEADER_HELP;
}

function secretHelp(editing: boolean, configured: boolean): string {
  if (!editing) {
    return 'Opcional. O valor é guardado em local seguro e não volta a aparecer.';
  }
  if (configured) {
    return 'Há um segredo configurado. Deixe vazio para mantê-lo ou digite um valor para trocá-lo.';
  }
  return 'Nenhum segredo configurado. Digite um valor para configurá-lo.';
}

type HttpFieldsProps = Pick<
  ConnectionFormFieldsProps,
  'draft' | 'problems' | 'editing' | 'secretConfigured' | 'onChange'
>;

/** Os campos que só a conexão HTTP tem: os dois cabeçalhos e o segredo. */
function HttpFields({
  draft,
  problems,
  editing,
  secretConfigured,
  onChange,
}: Readonly<HttpFieldsProps>) {
  return (
    <>
      <TextField
        help="Opcional. O nome do cabeçalho em que a chamada leva uma chave única, para o destino ignorar repetições, como Idempotency-Key."
        label="Cabeçalho de idempotência"
        onChange={(value) => onChange('idempotencyHeader', value)}
        problem={problems.idempotencyHeader}
        value={draft.idempotencyHeader}
      />
      <TextField
        help={authHeaderHelp(secretConfigured)}
        label="Cabeçalho do segredo"
        onChange={(value) => onChange('authHeader', value)}
        problem={problems.authHeader}
        value={draft.authHeader}
      />
      <TextField
        autoComplete="new-password"
        help={secretHelp(editing, secretConfigured)}
        label="Segredo"
        onChange={(value) => onChange('secret', value)}
        problem={problems.secret}
        type="password"
        value={draft.secret}
      />
    </>
  );
}

/** Os campos da conexão: os comuns e, só em `http`, os cabeçalhos e o segredo e, só em `email`, os domínios permitidos. */
export function ConnectionFormFields(
  props: Readonly<ConnectionFormFieldsProps>,
) {
  const { draft, problems, editing, onChange } = props;
  const destination =
    draft.type === 'http' ? HTTP_DESTINATION : EMAIL_DESTINATION;
  return (
    <>
      <TextField
        label="Nome"
        maxLength={CONNECTION_NAME_MAX_LENGTH}
        onChange={(value) => onChange('name', value)}
        problem={problems.name}
        value={draft.name}
      />
      <TypeField
        locked={editing}
        onChange={(value) => onChange('type', value)}
        value={draft.type}
      />
      <TextField
        help={destination.help}
        label={destination.label}
        onChange={(value) => onChange('destination', value)}
        placeholder={destination.placeholder}
        problem={problems.destination}
        value={draft.destination}
      />
      <TextField
        help="Quantas chamadas ao destino podem estar em andamento ao mesmo tempo."
        label="Capacidade"
        max={CONNECTION_CAPACITY_MAX}
        min={CONNECTION_CAPACITY_MIN}
        onChange={(value) => onChange('capacity', value)}
        problem={problems.capacity}
        type="number"
        value={draft.capacity}
      />
      <TextField
        help="O limite de chamadas por minuto da conexão, somando todas as atividades que a usam."
        label="Chamadas por minuto"
        max={CONNECTION_RATE_MAX}
        min={CONNECTION_RATE_MIN}
        onChange={(value) => onChange('ratePerMinute', value)}
        problem={problems.ratePerMinute}
        type="number"
        value={draft.ratePerMinute}
      />
      {draft.type === 'http' && <HttpFields {...props} />}
      {draft.type === 'email' && (
        <TextAreaField
          help={RECIPIENT_DOMAINS_HELP}
          label="Domínios de destinatário permitidos"
          onChange={(value) => onChange('allowedRecipientDomains', value)}
          placeholder="exemplo.com"
          problem={problems.allowedRecipientDomains}
          value={draft.allowedRecipientDomains}
        />
      )}
    </>
  );
}
