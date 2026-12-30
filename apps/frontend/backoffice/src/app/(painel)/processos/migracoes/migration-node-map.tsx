'use client';

import { CButton, CFormSelect } from '@coreui/react';
import { useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { MigrationApi } from '@/shared/api/migration-api';
import type { MigrationPlan } from '@/shared/api/migration-contract';
import { createIntentKeys } from '@/shared/hooks/use-intent-key';
import { EmptyState } from '@/shared/ui/states';
import {
  idsWithoutSameId,
  initialNodeMap,
  type NodeMapEdit,
  nodeMapToSave,
  refusalText,
} from './node-map-edit';
import type { NodeOption } from './version-nodes';

const NO_TARGET = '';
const HTTP_PRECONDITION_FAILED = 412;

export interface MigrationNodeMapProps {
  readonly api: MigrationApi;
  readonly workspaceId: string;
  readonly plan: MigrationPlan;
  readonly origin: readonly NodeOption[];
  readonly target: readonly NodeOption[];
  readonly onPlanChange: (plan: MigrationPlan) => void;
}

interface Notice {
  readonly tone: 'success' | 'warning' | 'danger';
  readonly text: string;
}

/** A tabela de nós da origem com o destino de cada um; grava o mapa com a revisão do plano lida. */
export function MigrationNodeMap(props: Readonly<MigrationNodeMapProps>) {
  const { api, workspaceId, plan, origin, target, onPlanChange } = props;
  const [edit, setEdit] = useState<NodeMapEdit>(() =>
    initialNodeMap(plan.nodeMap, origin, target),
  );
  const [notice, setNotice] = useState<Notice | null>(null);
  const [saving, setSaving] = useState(false);
  const [keys] = useState(createIntentKeys);
  useFormGuard({
    value: nodeMapToSave(edit),
    pristine: nodeMapToSave(initialNodeMap(plan.nodeMap, origin, target)),
  });

  if (origin.length === 0) {
    return <EmptyState message="A versão de origem não tem nós." />;
  }
  if (target.length === 0) {
    return <EmptyState message="A versão de destino não tem nós." />;
  }
  const unmatched = idsWithoutSameId(origin, target);

  async function save(): Promise<void> {
    setSaving(true);
    const intent = {
      workspaceId,
      planId: plan.id,
      nodeMap: nodeMapToSave(edit),
      revision: plan.revision,
    };
    const result = await api.replaceNodeMap({
      ...intent,
      idempotencyKey: keys.current(intent),
    });
    setSaving(false);
    if (result.ok) {
      keys.renew();
      onPlanChange(result.value);
      setNotice({ tone: 'success', text: 'Mapa gravado.' });
      return;
    }
    if (result.error.status === HTTP_PRECONDITION_FAILED) {
      await reloadKeepingEdit();
      return;
    }
    setNotice({ tone: 'danger', text: refusalText(result.error) });
  }

  async function reloadKeepingEdit(): Promise<void> {
    const fresh = await api.viewPlan({ workspaceId, planId: plan.id });
    if (fresh.ok) {
      onPlanChange(fresh.value);
    }
    setNotice({
      tone: 'warning',
      text: 'O plano mudou em outro lugar. A sua edição continua na tela; confira e grave de novo.',
    });
  }

  return (
    <div className="d-grid gap-3">
      <table className="table table-sm align-middle">
        <caption>Nós da origem e o nó de destino de cada um</caption>
        <thead>
          <tr>
            <th scope="col">Nó da origem</th>
            <th scope="col">Nó do destino</th>
          </tr>
        </thead>
        <tbody>
          {origin.map((node) => (
            <tr
              key={node.id}
              className={unmatched.has(node.id) ? 'table-warning' : undefined}
            >
              <td>
                {node.name}
                {unmatched.has(node.id) ? (
                  <span className="badge text-bg-warning ms-2">
                    Sem nó de mesmo ID no destino
                  </span>
                ) : null}
              </td>
              <td>
                <CFormSelect
                  aria-label={`Nó de destino para ${node.name}`}
                  value={edit[node.id] ?? NO_TARGET}
                  onChange={(event) =>
                    setEdit((before) => ({
                      ...before,
                      [node.id]: event.target.value,
                    }))
                  }
                >
                  <option value={NO_TARGET}>Sem correspondência</option>
                  {target.map((option) => (
                    <option key={option.id} value={option.id}>
                      {option.name}
                    </option>
                  ))}
                </CFormSelect>
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      {notice === null ? null : (
        <output className={`alert alert-${notice.tone} mb-0 d-block`}>
          {notice.text}
        </output>
      )}
      <div>
        <CButton
          color="primary"
          disabled={saving}
          type="button"
          onClick={() => void save()}
        >
          Gravar mapa
        </CButton>
      </div>
    </div>
  );
}
