'use client';

import {
  CButton,
  CCard,
  CCardBody,
  CCardHeader,
  CSpinner,
} from '@coreui/react';
import { useId, useState } from 'react';

import { useFormGuard } from '@/core/session/use-form-guard';
import type { AccessApi } from '@/shared/api/access-api';
import type { AgentOperators } from '@/shared/api/agent-contract';
import type { ApiError } from '@/shared/api/api-result';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { CheckField } from '@/shared/ui/check-field';
import { ErrorState, LoadingState } from '@/shared/ui/states';
import { useToast } from '@/shared/ui/toast';

import { RecordRefusal } from './record-refusal';
import { isStaleRevision } from './stale-reading';
import type { KeptLoad } from './use-kept-load';

export interface AgentOperatorsCardProps {
  readonly api: AccessApi;
  readonly workspaceId: string;
  readonly canManage: boolean;
  readonly operators: KeptLoad<AgentOperators>;
  /** Quantos agentes o espaço tem; `0` enquanto a lista não foi lida. */
  readonly agentCount: number;
}

function stateText(enabled: boolean): string {
  return enabled ? 'ligada' : 'desligada';
}

function keptAgentsText(count: number): string {
  const agents =
    count === 1
      ? 'O agente cadastrado continua guardado'
      : `Os ${count} agentes cadastrados continuam guardados`;
  return `${agents}, mas nenhuma etapa de processo os usa com a chave desligada.`;
}

/** A chave dos agentes operadores no espaço. Quem não tem `workspace:manage` só a lê. */
export function AgentOperatorsCard(props: Readonly<AgentOperatorsCardProps>) {
  const { operators } = props;
  const titleId = useId();

  return (
    <CCard aria-labelledby={titleId} className="mb-3" role="region">
      <CCardHeader>
        <h2 className="h6 mb-0" id={titleId}>
          Chave dos agentes operadores
        </h2>
      </CCardHeader>
      <CCardBody>
        {operators.value === null && operators.failure === null && (
          <LoadingState label="Carregando a chave dos agentes…" rows={2} />
        )}
        {operators.failure !== null && (
          <ErrorState message={operators.failure} onRetry={operators.reload} />
        )}
        {operators.value !== null && (
          <OperatorsSwitch {...props} saved={operators.value} />
        )}
      </CCardBody>
    </CCard>
  );
}

interface OperatorsSwitchProps extends AgentOperatorsCardProps {
  readonly saved: AgentOperators;
}

function OperatorsSwitch({
  api,
  workspaceId,
  canManage,
  operators,
  agentCount,
  saved,
}: Readonly<OperatorsSwitchProps>) {
  const baseId = useId();
  const toast = useToast();
  const [choice, setChoice] = useState<boolean | null>(null);
  const [saving, setSaving] = useState(false);
  const [refusal, setRefusal] = useState<ApiError | null>(null);
  const enabled = choice ?? saved.enabled;
  useFormGuard({ value: enabled, pristine: saved.enabled });
  const change = { workspaceId, enabled, revision: saved.revision };
  const intent = useIntentKey(change);
  const warning = !enabled && agentCount > 0;

  const save = async () => {
    setSaving(true);
    setRefusal(null);
    const result = await api.changeAgentOperators({
      ...change,
      idempotencyKey: intent.current(),
    });
    setSaving(false);
    if (!result.ok) {
      setRefusal(result.error);
      if (isStaleRevision(result.error)) {
        operators.reload();
      }
      return;
    }
    intent.renew();
    setChoice(null);
    operators.replace(result.value);
    toast.success(`Agentes operadores: chave ${stateText(enabled)}.`);
  };

  return (
    <form
      onSubmit={(event) => {
        event.preventDefault();
        void save();
      }}
    >
      {canManage ? (
        <CheckField
          checked={enabled}
          className="mb-3"
          describedBy={warning ? `${baseId}-kept` : undefined}
          disabled={saving}
          id={`${baseId}-enabled`}
          label="Ligar os agentes operadores neste espaço"
          onChange={(next) => {
            setChoice(next);
            setRefusal(null);
          }}
        />
      ) : (
        <p>
          A chave está {stateText(saved.enabled)}. Só quem administra o espaço a
          altera.
        </p>
      )}
      {warning && (
        <p className="text-body-secondary" id={`${baseId}-kept`}>
          {keptAgentsText(agentCount)}
        </p>
      )}
      {canManage && (
        <CButton
          color="primary"
          disabled={saving || enabled === saved.enabled}
          size="sm"
          type="submit"
        >
          {saving && <CSpinner aria-hidden="true" className="me-2" size="sm" />}
          Salvar chave
        </CButton>
      )}
      <RecordRefusal
        current={`chave ${stateText(saved.enabled)}`}
        error={refusal}
      />
    </form>
  );
}
