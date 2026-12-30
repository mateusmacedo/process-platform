'use client';

import {
  CButton,
  CCard,
  CCardBody,
  CCardHeader,
  CFormLabel,
  CFormSelect,
  CSpinner,
} from '@coreui/react';
import { useCallback, useEffect, useId, useRef, useState } from 'react';

import { useFormGuard } from '@/core/session/use-form-guard';
import type { AssistanceApi } from '@/shared/api/assistance-api';
import {
  ASSISTANCE_PROVIDERS,
  type AssistanceProvider,
  type AssistanceSettings,
} from '@/shared/api/assistance-contract';
import { assistanceErrorMessage } from '@/shared/api/assistance-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { useIntentKey } from '@/shared/hooks/use-intent-key';
import { CheckField } from '@/shared/ui/check-field';
import { ConfirmModal } from '@/shared/ui/confirm-modal';
import { ErrorState, LoadingState } from '@/shared/ui/states';
import { useToast } from '@/shared/ui/toast';

import { AssistanceSpendSummary } from './assistance-spend';

const PRECONDITION_FAILED = 412;

const PROVIDER_LABELS: Readonly<Record<AssistanceProvider, string>> = {
  anthropic: 'Anthropic',
  openai: 'OpenAI',
};

type Load =
  | { readonly status: 'loading' }
  | { readonly status: 'error'; readonly message: string }
  | { readonly status: 'ready'; readonly settings: AssistanceSettings };

interface SettingsLoadParams {
  readonly api: AssistanceApi;
  readonly workspaceId: string;
}

function useSettings({ api, workspaceId }: SettingsLoadParams) {
  const [load, setLoad] = useState<Load>({ status: 'loading' });
  const latest = useRef(0);

  const reload = useCallback(async () => {
    latest.current += 1;
    const reading = latest.current;
    const result = await api.readSettings({ workspaceId });
    if (reading !== latest.current) {
      return;
    }
    if (result.ok) {
      setLoad({ status: 'ready', settings: result.value });
      return;
    }
    const message = assistanceErrorMessage(result.error);
    setLoad({ status: 'error', message });
  }, [api, workspaceId]);

  useEffect(() => {
    void reload();
    return () => {
      latest.current += 1;
    };
  }, [reload]);

  const replace = useCallback((settings: AssistanceSettings) => {
    latest.current += 1;
    setLoad({ status: 'ready', settings });
  }, []);

  return { load, reload, replace };
}

export interface AssistanceCardProps {
  readonly workspaceId: string;
}

/** A operação assistida do espaço: ligar, desligar e o fornecedor. Quem chama só a mostra a quem tem `workspace:manage`. */
export function AssistanceCard({ workspaceId }: Readonly<AssistanceCardProps>) {
  const { assistance } = usePanelApi();
  const { load, reload, replace } = useSettings({
    api: assistance,
    workspaceId,
  });
  const [notice, setNotice] = useState<string | null>(null);
  const titleId = useId();

  return (
    <CCard aria-labelledby={titleId} className="mb-3" role="region">
      <CCardHeader>
        <h2 className="h6 mb-0" id={titleId}>
          Operação assistida
        </h2>
      </CCardHeader>
      <CCardBody>
        {notice && (
          <div className="alert alert-warning" role="alert">
            {notice}
          </div>
        )}
        {load.status === 'loading' && (
          <LoadingState label="Carregando a operação assistida…" rows={2} />
        )}
        {load.status === 'error' && (
          <ErrorState message={load.message} onRetry={() => void reload()} />
        )}
        {load.status === 'ready' && (
          <AssistanceSpendSummary spend={load.settings.spend} />
        )}
        {load.status === 'ready' && (
          <SettingsForm
            api={assistance}
            key={load.settings.revision}
            onNotice={setNotice}
            onSaved={replace}
            onStale={() => void reload()}
            settings={load.settings}
            workspaceId={workspaceId}
          />
        )}
      </CCardBody>
    </CCard>
  );
}

interface SettingsFormProps {
  readonly api: AssistanceApi;
  readonly workspaceId: string;
  readonly settings: AssistanceSettings;
  readonly onNotice: (notice: string | null) => void;
  readonly onSaved: (settings: AssistanceSettings) => void;
  readonly onStale: () => void;
}

/** Quantos pedidos estão em andamento; `unknown` quando a lista não pôde ser lida. */
type OpenRequests = number | 'unknown';

function openRequestsWarning(open: OpenRequests): string {
  if (open === 'unknown') {
    return 'Não foi possível conferir os pedidos em andamento. Pode haver pedidos em andamento, e desligar os encerra.';
  }
  const requests = open === 1 ? 'pedido em andamento' : 'pedidos em andamento';
  return `Há ${open} ${requests}. Desligar encerra o que ainda não tem resposta.`;
}

interface SettingsIntent {
  readonly workspaceId: string;
  readonly enabled: boolean;
  readonly provider: AssistanceProvider | undefined;
  readonly revision: number;
}

interface SavingParams {
  readonly api: AssistanceApi;
  readonly change: SettingsIntent;
  readonly turningOff: boolean;
  readonly onNotice: (notice: string | null) => void;
  readonly onSaved: (settings: AssistanceSettings) => void;
  readonly onStale: () => void;
  readonly setBusy: (busy: boolean) => void;
}

// WHY: desligar encerra os pedidos em andamento e é a saída num incidente: sem conseguir contá-los, o painel
// confirma avisando, e não impede.
function useSettingsSaving(params: SavingParams) {
  const { api, change, onNotice, setBusy } = params;
  const toast = useToast();
  const intent = useIntentKey(change);
  const [openRequests, setOpenRequests] = useState<OpenRequests | null>(null);

  const save = async () => {
    setBusy(true);
    onNotice(null);
    const result = await api.changeSettings({
      ...change,
      idempotencyKey: intent.current(),
    });
    setBusy(false);
    setOpenRequests(null);
    if (!result.ok) {
      onNotice(assistanceErrorMessage(result.error));
      if (result.error.status === PRECONDITION_FAILED) {
        params.onStale();
      }
      return;
    }
    intent.renew();
    toast.success('Operação assistida atualizada.');
    params.onSaved(result.value);
  };

  const submit = async () => {
    if (!params.turningOff) {
      await save();
      return;
    }
    setBusy(true);
    onNotice(null);
    const open = await api.listOpenSuggestions({
      workspaceId: change.workspaceId,
    });
    setBusy(false);
    if (!open.ok) {
      setOpenRequests('unknown');
      return;
    }
    if (open.value.length === 0) {
      await save();
      return;
    }
    setOpenRequests(open.value.length);
  };

  return {
    openRequests,
    dismiss: () => setOpenRequests(null),
    save,
    submit,
  };
}

interface Draft {
  readonly enabled: boolean;
  readonly provider: AssistanceProvider | '';
}

function SettingsForm({
  api,
  workspaceId,
  settings,
  onNotice,
  onSaved,
  onStale,
}: Readonly<SettingsFormProps>) {
  const baseId = useId();
  const saved: Draft = {
    enabled: settings.enabled,
    provider: settings.provider ?? '',
  };
  const [draft, setDraft] = useState<Draft>(saved);
  const [busy, setBusy] = useState(false);
  useFormGuard({ value: draft, pristine: saved });
  const change = {
    workspaceId,
    enabled: draft.enabled,
    provider: draft.provider === '' ? undefined : draft.provider,
    revision: settings.revision,
  };
  const changed =
    draft.enabled !== saved.enabled || draft.provider !== saved.provider;
  const incomplete = draft.enabled && draft.provider === '';

  const { openRequests, dismiss, save, submit } = useSettingsSaving({
    api,
    change,
    turningOff: saved.enabled && !draft.enabled,
    onNotice,
    onSaved,
    onStale,
    setBusy,
  });

  return (
    <form
      onSubmit={(event) => {
        event.preventDefault();
        void submit();
      }}
    >
      <CheckField
        checked={draft.enabled}
        className="mb-3"
        disabled={busy}
        id={`${baseId}-enabled`}
        label="Ligar a operação assistida neste espaço"
        onChange={(enabled) => setDraft({ ...draft, enabled })}
      />
      <CFormLabel htmlFor={`${baseId}-provider`}>Fornecedor</CFormLabel>
      <CFormSelect
        className="mb-3 w-auto"
        disabled={busy}
        id={`${baseId}-provider`}
        onChange={(event) =>
          setDraft({
            ...draft,
            provider: event.target.value as AssistanceProvider | '',
          })
        }
        value={draft.provider}
      >
        <option value="">Escolha um fornecedor</option>
        {ASSISTANCE_PROVIDERS.map((provider) => (
          <option key={provider} value={provider}>
            {PROVIDER_LABELS[provider]}
          </option>
        ))}
      </CFormSelect>
      <CButton
        color="primary"
        disabled={busy || !changed || incomplete}
        size="sm"
        type="submit"
      >
        {busy && <CSpinner aria-hidden="true" className="me-2" size="sm" />}
        Salvar
      </CButton>
      {openRequests !== null && (
        <ConfirmModal
          busy={busy}
          confirmColor="danger"
          confirmLabel="Desligar"
          onCancel={dismiss}
          onConfirm={save}
          title="Desligar a operação assistida"
          visible
        >
          {openRequestsWarning(openRequests)}
        </ConfirmModal>
      )}
    </form>
  );
}
