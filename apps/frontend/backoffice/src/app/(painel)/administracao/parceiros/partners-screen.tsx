'use client';

import { CButton, CFormLabel, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';
import { useOptionalSession } from '@/core/session/session-context';
import type { PartnerApi } from '@/shared/api/partner-api';
import { defaultPartnerApi } from '@/shared/api/partner-api-default';
import {
  PARTNER_TYPES,
  type PartnerData,
  type PartnerType,
} from '@/shared/api/partner-contract';
import type { PagedList } from '@/shared/hooks/use-paged-list';
import { useScreenReady } from '@/shared/hooks/use-screen-ready';
import { knownOption } from '@/shared/process/stored-values';
import { EmptyState, ErrorState, LoadingState } from '@/shared/ui/states';

import { PartnerFormDialog } from './partner-form-dialog';
import { PartnerRemoveDialog } from './partner-remove-dialog';
import { PartnerTable } from './partner-table';
import { PARTNER_TYPE_LABELS } from './partner-type-labels';
import { PartnerUsageDialog } from './partner-usage-dialog';
import { usePartnerList } from './use-partner-list';

/** A janela aberta sobre a lista: o formulário (`partner` nulo cria), onde ele é usado ou a confirmação de remover. */
type PartnerDialog =
  | { readonly kind: 'form'; readonly partner: PartnerData | null }
  | { readonly kind: 'usage'; readonly partner: PartnerData }
  | { readonly kind: 'remove'; readonly partner: PartnerData };

const EVERY_TYPE = '';

interface TypeFilterProps {
  readonly value?: PartnerType;
  readonly onChange: (type?: PartnerType) => void;
}

function TypeFilter({ value, onChange }: Readonly<TypeFilterProps>) {
  const id = useId();
  return (
    <div>
      <CFormLabel htmlFor={id}>Filtrar por tipo</CFormLabel>
      <CFormSelect
        id={id}
        onChange={(event) =>
          onChange(
            knownOption({ value: event.target.value, options: PARTNER_TYPES }),
          )
        }
        value={value ?? EVERY_TYPE}
      >
        <option value={EVERY_TYPE}>Todos os tipos</option>
        {PARTNER_TYPES.map((type) => (
          <option key={type} value={type}>
            {PARTNER_TYPE_LABELS[type]}
          </option>
        ))}
      </CFormSelect>
    </div>
  );
}

interface NewPartnerButtonProps {
  readonly onClick: () => void;
}

function NewPartnerButton({ onClick }: Readonly<NewPartnerButtonProps>) {
  return (
    <CButton color="primary" onClick={onClick} type="button">
      Novo parceiro
    </CButton>
  );
}

interface PartnersBodyProps {
  readonly list: PagedList<PartnerData>;
  readonly filtered: boolean;
  readonly onCreate: () => void;
  readonly onShowUsage: (partner: PartnerData) => void;
  readonly onEdit: (partner: PartnerData) => void;
  readonly onRemove: (partner: PartnerData) => void;
}

function PartnersBody({
  list,
  filtered,
  onCreate,
  onShowUsage,
  onEdit,
  onRemove,
}: Readonly<PartnersBodyProps>) {
  const { phase, items } = list;
  useScreenReady(phase.kind !== 'ready');
  if (phase.kind === 'loading') {
    return <LoadingState label="Carregando os parceiros…" />;
  }
  if (phase.kind === 'failed') {
    return <ErrorState message={phase.message} onRetry={list.retry} />;
  }
  if (items.length === 0) {
    const message = filtered
      ? 'Nenhum parceiro deste tipo.'
      : 'Nenhum parceiro cadastrado.';
    return (
      <EmptyState message={message}>
        <NewPartnerButton onClick={onCreate} />
      </EmptyState>
    );
  }
  return (
    <PartnerTable
      onEdit={onEdit}
      onRemove={onRemove}
      onShowUsage={onShowUsage}
      partners={items}
    />
  );
}

interface PartnerDialogsProps {
  readonly api: PartnerApi;
  readonly workspaceId: string;
  readonly dialog: PartnerDialog | null;
  readonly onClose: () => void;
  readonly onChanged: () => void;
}

function PartnerDialogs({
  api,
  workspaceId,
  dialog,
  onClose,
  onChanged,
}: Readonly<PartnerDialogsProps>) {
  if (dialog?.kind === 'remove') {
    return (
      <PartnerRemoveDialog
        api={api}
        key={dialog.partner.partnerId}
        onClose={onClose}
        onRemoved={onChanged}
        partner={dialog.partner}
      />
    );
  }
  if (dialog?.kind === 'usage') {
    return (
      <PartnerUsageDialog
        api={api}
        key={dialog.partner.partnerId}
        onClose={onClose}
        partner={dialog.partner}
      />
    );
  }
  if (dialog?.kind === 'form') {
    return (
      <PartnerFormDialog
        api={api}
        key={dialog.partner?.partnerId ?? 'new'}
        onClose={onClose}
        onSaved={onChanged}
        partner={dialog.partner}
        workspaceId={workspaceId}
      />
    );
  }
  return null;
}

interface PartnersContentProps {
  readonly api: PartnerApi;
  readonly workspaceId: string;
}

function PartnersContent({ api, workspaceId }: Readonly<PartnersContentProps>) {
  const [type, setType] = useState<PartnerType>();
  const [dialog, setDialog] = useState<PartnerDialog | null>(null);
  const list = usePartnerList({ api, workspaceId, type });
  const openCreation = () => setDialog({ kind: 'form', partner: null });
  return (
    <>
      <div className="d-flex flex-wrap justify-content-between align-items-end gap-2 mb-3">
        <TypeFilter onChange={setType} value={type} />
        {list.items.length > 0 && <NewPartnerButton onClick={openCreation} />}
      </div>
      <PartnersBody
        filtered={type !== undefined}
        list={list}
        onCreate={openCreation}
        onEdit={(partner) => setDialog({ kind: 'form', partner })}
        onRemove={(partner) => setDialog({ kind: 'remove', partner })}
        onShowUsage={(partner) => setDialog({ kind: 'usage', partner })}
      />
      <PartnerDialogs
        api={api}
        dialog={dialog}
        onChanged={list.reload}
        onClose={() => setDialog(null)}
        workspaceId={workspaceId}
      />
    </>
  );
}

export interface PartnersScreenProps {
  readonly api?: PartnerApi;
}

/**
 * "Parceiros": as empresas e os papéis com que os processos do workspace ativo conversam, lidos do serviço `process`.
 * Quem administra o espaço (`workspace:manage`, conferida pelo menu e pela rota) cria, edita e remove.
 */
export function PartnersScreen({
  api = defaultPartnerApi,
}: Readonly<PartnersScreenProps>) {
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  if (!workspaceId) {
    return (
      <EmptyState message="Escolha um espaço de trabalho para ver os parceiros." />
    );
  }
  return (
    <PartnersContent api={api} key={workspaceId} workspaceId={workspaceId} />
  );
}
