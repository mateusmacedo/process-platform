'use client';

import {
  CBadge,
  CButton,
  CTable,
  CTableBody,
  CTableDataCell,
  CTableHead,
  CTableHeaderCell,
  CTableRow,
} from '@coreui/react';

import type { AutomationData } from '@/shared/api/automation-contract';

import { INTERVAL_UNITS, intervalOf, TRIGGER_EVENTS } from './automation-draft';

/** O nome que a tela mostra para o gatilho; um evento que a tela não conhece aparece pelo tipo, sem traduzir. */
export function triggerLabel(automation: AutomationData): string {
  const trigger = automation.trigger;
  if (trigger.kind === 'schedule') {
    return scheduleLabel(trigger.intervalSeconds);
  }
  const event = TRIGGER_EVENTS.find((item) => item.type === trigger.type);
  if (event !== undefined) {
    return event.label;
  }
  return trigger.type ?? 'Gatilho sem evento';
}

function scheduleLabel(seconds: number | null): string {
  if (seconds === null) {
    return 'Agenda sem intervalo';
  }
  const { value, unit } = intervalOf(seconds);
  const label = INTERVAL_UNITS.find((option) => option.unit === unit)?.label;
  return `Agenda a cada ${value} ${label ?? ''}`.trim();
}

export interface AutomationTableProps {
  readonly automations: readonly AutomationData[];
  /** Quem tem `boards:update` vê e pode mexer; quem só lê vê a lista sem os botões de edição. */
  readonly canEdit: boolean;
  readonly busyId: string | null;
  readonly onEdit: (automation: AutomationData) => void;
  readonly onTest: (automation: AutomationData) => void;
  readonly onHistory: (automation: AutomationData) => void;
  readonly onToggle: (automation: AutomationData) => void;
  readonly onRemove: (automation: AutomationData) => void;
}

interface RowActionsProps {
  readonly automation: AutomationData;
  readonly busy: boolean;
  readonly onEdit: (automation: AutomationData) => void;
  readonly onTest: (automation: AutomationData) => void;
  readonly onToggle: (automation: AutomationData) => void;
  readonly onRemove: (automation: AutomationData) => void;
}

function RowActions({
  automation,
  busy,
  onEdit,
  onTest,
  onToggle,
  onRemove,
}: Readonly<RowActionsProps>) {
  const toggleLabel = automation.enabled ? 'Desligar' : 'Ligar';
  return (
    <div className="d-flex flex-wrap gap-1">
      <CButton
        color="secondary"
        disabled={busy}
        onClick={() => onToggle(automation)}
        size="sm"
        type="button"
        variant="ghost"
      >
        {toggleLabel}
      </CButton>
      <CButton
        color="secondary"
        disabled={busy}
        onClick={() => onEdit(automation)}
        size="sm"
        type="button"
        variant="ghost"
      >
        Editar
      </CButton>
      <CButton
        color="secondary"
        disabled={busy}
        onClick={() => onTest(automation)}
        size="sm"
        type="button"
        variant="ghost"
      >
        Testar
      </CButton>
      <CButton
        color="danger"
        disabled={busy}
        onClick={() => onRemove(automation)}
        size="sm"
        type="button"
        variant="ghost"
      >
        Excluir
      </CButton>
    </div>
  );
}

/**
 * A lista das automações do quadro: nome, gatilho e se está ligada. Sem `boards:update`, a linha só mostra o que a
 * pessoa lê; os botões de ligar, editar, testar e excluir não aparecem.
 */
export function AutomationTable(props: Readonly<AutomationTableProps>) {
  const {
    automations,
    canEdit,
    busyId,
    onEdit,
    onTest,
    onHistory,
    onToggle,
    onRemove,
  } = props;
  return (
    <CTable align="middle" hover responsive>
      <CTableHead>
        <CTableRow>
          <CTableHeaderCell scope="col">Nome</CTableHeaderCell>
          <CTableHeaderCell scope="col">Gatilho</CTableHeaderCell>
          <CTableHeaderCell scope="col">Situação</CTableHeaderCell>
          <CTableHeaderCell scope="col">Execuções</CTableHeaderCell>
          {canEdit && <CTableHeaderCell scope="col">Ações</CTableHeaderCell>}
        </CTableRow>
      </CTableHead>
      <CTableBody>
        {automations.map((automation) => (
          <CTableRow key={automation.id}>
            <CTableDataCell>{automation.name}</CTableDataCell>
            <CTableDataCell>{triggerLabel(automation)}</CTableDataCell>
            <CTableDataCell>
              <CBadge color={automation.enabled ? 'success' : 'secondary'}>
                {automation.enabled ? 'Ligada' : 'Desligada'}
              </CBadge>
            </CTableDataCell>
            <CTableDataCell>
              <CButton
                aria-label={`Histórico de ${automation.name}`}
                color="secondary"
                onClick={() => onHistory(automation)}
                size="sm"
                type="button"
                variant="ghost"
              >
                Histórico
              </CButton>
            </CTableDataCell>
            {canEdit && (
              <CTableDataCell>
                <RowActions
                  automation={automation}
                  busy={busyId === automation.id}
                  onEdit={onEdit}
                  onRemove={onRemove}
                  onTest={onTest}
                  onToggle={onToggle}
                />
              </CTableDataCell>
            )}
          </CTableRow>
        ))}
      </CTableBody>
    </CTable>
  );
}
