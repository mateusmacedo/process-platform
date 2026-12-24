'use client';

import { CButton } from '@coreui/react';

import {
  displayNameOf,
  type WorkspaceMember,
} from '@/shared/api/access-contract';

import type { MemberDialog } from './member-dialogs';

export interface MemberActionsProps {
  readonly member: WorkspaceMember;
  readonly canManage: boolean;
  readonly canManageAttributes: boolean;
  readonly onOpen: (dialog: MemberDialog) => void;
}

/** Os botões da linha de um membro, cada um só para quem tem a permissão dele no espaço. */
export function MemberActions({
  member,
  canManage,
  canManageAttributes,
  onOpen,
}: Readonly<MemberActionsProps>) {
  const name = displayNameOf(member);
  return (
    <div className="d-flex flex-wrap gap-1">
      {canManage && (
        <CButton
          aria-label={`Trocar os papéis de ${name}`}
          color="secondary"
          onClick={() => onOpen({ kind: 'roles', member })}
          size="sm"
          type="button"
          variant="outline"
        >
          Trocar papéis
        </CButton>
      )}
      {canManageAttributes && (
        <CButton
          aria-label={`Editar os atributos de ${name}`}
          color="secondary"
          onClick={() => onOpen({ kind: 'attributes', member })}
          size="sm"
          type="button"
          variant="outline"
        >
          Editar atributos
        </CButton>
      )}
      {canManage && (
        <CButton
          aria-label={`Remover ${name}`}
          color="danger"
          onClick={() => onOpen({ kind: 'remove', member })}
          size="sm"
          type="button"
          variant="outline"
        >
          Remover
        </CButton>
      )}
    </div>
  );
}
