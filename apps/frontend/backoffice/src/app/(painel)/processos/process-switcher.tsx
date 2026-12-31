import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import {
  CButton,
  CDropdown,
  CDropdownDivider,
  CDropdownItem,
  CDropdownMenu,
  CDropdownToggle,
  CFormSelect,
} from '@coreui/react';
import { useId } from 'react';

import type { ProcessSummary } from '@/shared/api/process-contract';

import type { ProcessPermissions } from './process-permissions';
import { type ProcessStatusParams, processStatus } from './process-status';

/** Janelas que o seletor abre. */
export type CatalogDialogKind =
  | 'new'
  | 'describe-new'
  | 'rename'
  | 'describe'
  | 'archive'
  | 'archived';

export interface ProcessSwitcherProps {
  /** Processos não arquivados, na ordem do serviço. */
  readonly live: readonly ProcessSummary[];
  readonly active: ProcessSummary | undefined;
  /** A última versão publicada do processo aberto, já lida; sem ela, o selo não sabe das alterações não publicadas. */
  readonly latest: ProcessStatusParams['latest'];
  readonly archivedCount: number;
  readonly permissions: ProcessPermissions;
  /** A chave da operação assistida do espaço, já cruzada com a permissão de criar. */
  readonly canDescribe?: boolean;
  readonly onSelect: (processId: string) => void;
  readonly onDuplicate: () => void;
  readonly onOpenDialog: (kind: CatalogDialogKind) => void;
}

const STATUS_BADGE = {
  draft: 'text-bg-secondary',
  published: 'text-bg-success',
  changed: 'text-bg-warning',
} as const;

interface ProcessMenuProps
  extends Pick<
    ProcessSwitcherProps,
    'archivedCount' | 'permissions' | 'onDuplicate' | 'onOpenDialog'
  > {
  readonly processName: string;
  /** O último processo ativo não pode ser arquivado: o editor precisa de um processo aberto. */
  readonly canArchive: boolean;
}

function ProcessMenu({
  processName,
  canArchive,
  archivedCount,
  permissions,
  onDuplicate,
  onOpenDialog,
}: Readonly<ProcessMenuProps>) {
  const { create, update } = permissions;
  return (
    <CDropdown placement="bottom-end">
      <CDropdownToggle
        color="secondary"
        variant="outline"
        size="sm"
        aria-label={`Ações do processo ${processName}`}
      >
        Ações do processo
      </CDropdownToggle>
      <CDropdownMenu>
        {update ? (
          <>
            <CDropdownItem
              as="button"
              type="button"
              onClick={() => onOpenDialog('rename')}
            >
              Renomear processo
            </CDropdownItem>
            <CDropdownItem
              as="button"
              type="button"
              onClick={() => onOpenDialog('describe')}
            >
              Editar descrição
            </CDropdownItem>
          </>
        ) : null}
        {create ? (
          <CDropdownItem as="button" type="button" onClick={onDuplicate}>
            Duplicar processo
          </CDropdownItem>
        ) : null}
        {update ? (
          <CDropdownItem
            as="button"
            type="button"
            disabled={!canArchive}
            title={
              canArchive
                ? undefined
                : 'O único processo ativo não pode ser arquivado.'
            }
            onClick={() => onOpenDialog('archive')}
          >
            Arquivar processo
          </CDropdownItem>
        ) : null}
        <CDropdownDivider />
        <CDropdownItem
          as="button"
          type="button"
          onClick={() => onOpenDialog('archived')}
        >
          {`Arquivados (${archivedCount})`}
        </CDropdownItem>
      </CDropdownMenu>
    </CDropdown>
  );
}

/**
 * Escolha do processo aberto no editor, a situação dele no catálogo e as ações do catálogo: criar, renomear, editar a
 * descrição, duplicar, arquivar e restaurar os arquivados.
 */
export function ProcessSwitcher({
  live,
  active,
  latest,
  archivedCount,
  permissions,
  canDescribe = false,
  onSelect,
  onDuplicate,
  onOpenDialog,
}: Readonly<ProcessSwitcherProps>) {
  const selectId = useId();
  const status =
    active === undefined
      ? undefined
      : processStatus({ process: active, latest });
  return (
    <div className="d-flex flex-wrap align-items-end gap-2 mb-2">
      <div>
        <CFormSelect
          id={selectId}
          label="Processo"
          size="sm"
          value={active?.id ?? ''}
          onChange={(event) => onSelect(event.target.value)}
        >
          {active === undefined ? (
            <option value="">Nenhum processo aberto</option>
          ) : null}
          {live.map((process) => (
            <option key={process.id} value={process.id}>
              {process.name}
            </option>
          ))}
        </CFormSelect>
      </div>
      {status === undefined ? null : (
        <span className={`badge mb-1 ${STATUS_BADGE[status.kind]}`}>
          {status.label}
        </span>
      )}
      {permissions.create ? (
        <CButton
          type="button"
          color="primary"
          variant="outline"
          size="sm"
          onClick={() => onOpenDialog('new')}
        >
          <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
          Novo processo
        </CButton>
      ) : null}
      {canDescribe ? (
        <CButton
          type="button"
          color="primary"
          variant="outline"
          size="sm"
          onClick={() => onOpenDialog('describe-new')}
        >
          Descrever processo
        </CButton>
      ) : null}
      {active === undefined ? (
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          onClick={() => onOpenDialog('archived')}
        >
          {`Arquivados (${archivedCount})`}
        </CButton>
      ) : (
        <ProcessMenu
          processName={active.name}
          canArchive={live.length > 1}
          archivedCount={archivedCount}
          permissions={permissions}
          onDuplicate={onDuplicate}
          onOpenDialog={onOpenDialog}
        />
      )}
      {active?.description ? (
        <p className="small text-body-secondary mb-0 w-100">
          {active.description}
        </p>
      ) : null}
    </div>
  );
}
