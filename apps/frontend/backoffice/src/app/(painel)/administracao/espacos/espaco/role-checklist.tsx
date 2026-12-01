'use client';

import { useId } from 'react';

import type { WorkspaceRole } from '@/shared/api/access-contract';
import { CheckField } from '@/shared/ui/check-field';

export interface RoleChecklistProps {
  readonly roles: readonly WorkspaceRole[];
  readonly chosen: ReadonlySet<string>;
  readonly onChange: (chosen: ReadonlySet<string>) => void;
  readonly legend: string;
}

/** Os papéis do espaço para marcar; o membro precisa de ao menos um. */
export function RoleChecklist({
  roles,
  chosen,
  onChange,
  legend,
}: Readonly<RoleChecklistProps>) {
  const baseId = useId();

  const toggle = (roleId: string, checked: boolean) => {
    const next = new Set(chosen);
    if (checked) {
      next.add(roleId);
    } else {
      next.delete(roleId);
    }
    onChange(next);
  };

  if (roles.length === 0) {
    return (
      <p className="text-body-secondary mb-0">
        Este espaço ainda não tem papéis. Crie um na aba Papéis.
      </p>
    );
  }
  return (
    <fieldset>
      <legend className="fs-6">{legend}</legend>
      {roles.map((role) => (
        <CheckField
          checked={chosen.has(role.id)}
          id={`${baseId}-${role.id}`}
          key={role.id}
          label={role.name}
          onChange={(checked) => toggle(role.id, checked)}
        />
      ))}
    </fieldset>
  );
}
