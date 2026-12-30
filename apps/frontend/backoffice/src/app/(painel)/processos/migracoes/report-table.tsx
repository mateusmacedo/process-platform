import {
  CBadge,
  CTable,
  CTableBody,
  CTableDataCell,
  CTableHead,
  CTableHeaderCell,
  CTableRow,
} from '@coreui/react';
import { migrationBlockText } from '@/shared/api/migration-block-texts';
import type { MigrationEntry } from '@/shared/api/migration-contract';
import { CheckField } from '@/shared/ui/check-field';
import { PanelLink } from '@/shared/ui/panel-link';
import type { CardLabels } from './use-card-titles';
import { type NodeOption, nodeNameOf } from './version-nodes';

export interface ReportTableProps {
  readonly entries: readonly MigrationEntry[];
  readonly selected: readonly string[];
  readonly stepNodes: readonly NodeOption[];
  readonly cardLabels: CardLabels;
  readonly onToggle: (runId: string) => void;
}

const MIGRATABLE_BADGE = { color: 'success', text: 'Migrável' } as const;
const BLOCKED_BADGE = { color: 'danger', text: 'Não migra' } as const;
const EMPTY_CELL = '—';
const LOADING_CELL = 'Carregando…';

function cardCell(cardId: string | null, labels: CardLabels): string {
  if (cardId === null) {
    return EMPTY_CELL;
  }
  const label = labels.get(cardId);
  if (label === undefined) {
    return LOADING_CELL;
  }
  return label ?? cardId;
}

function runHref(runId: string): string {
  return `/processos/execucao?run=${encodeURIComponent(runId)}`;
}

/** Tabela das execuções analisadas: só as migráveis aceitam seleção. */
export function ReportTable(props: ReportTableProps) {
  const { entries, selected, stepNodes, cardLabels, onToggle } = props;
  return (
    <CTable>
      <CTableHead>
        <CTableRow>
          <CTableHeaderCell scope="col">Selecionar</CTableHeaderCell>
          <CTableHeaderCell scope="col">Execução</CTableHeaderCell>
          <CTableHeaderCell scope="col">Cartão</CTableHeaderCell>
          <CTableHeaderCell scope="col">Etapa em espera</CTableHeaderCell>
          <CTableHeaderCell scope="col">Veredito</CTableHeaderCell>
          <CTableHeaderCell scope="col">Motivos e avisos</CTableHeaderCell>
        </CTableRow>
      </CTableHead>
      <CTableBody>
        {entries.map((entry) => (
          <ReportRow
            key={entry.runId}
            entry={entry}
            checked={selected.includes(entry.runId)}
            stepNodes={stepNodes}
            cardLabels={cardLabels}
            onToggle={onToggle}
          />
        ))}
      </CTableBody>
    </CTable>
  );
}

interface ReportRowProps {
  readonly entry: MigrationEntry;
  readonly checked: boolean;
  readonly stepNodes: readonly NodeOption[];
  readonly cardLabels: CardLabels;
  readonly onToggle: (runId: string) => void;
}

function ReportRow(props: ReportRowProps) {
  const { entry, checked, stepNodes, cardLabels, onToggle } = props;
  const migratable = entry.verdict === 'migratable';
  const badge = migratable ? MIGRATABLE_BADGE : BLOCKED_BADGE;
  return (
    <CTableRow>
      <CTableDataCell>
        {migratable ? (
          <CheckField
            id={`migration-run-${entry.runId}`}
            label={null}
            accessibleName={`Selecionar a execução ${entry.runId}`}
            checked={checked}
            onChange={() => onToggle(entry.runId)}
          />
        ) : null}
      </CTableDataCell>
      <CTableDataCell>
        <PanelLink href={runHref(entry.runId)}>{entry.runId}</PanelLink>
      </CTableDataCell>
      <CTableDataCell>{cardCell(entry.cardId, cardLabels)}</CTableDataCell>
      <CTableDataCell>
        {entry.stepRef === null
          ? EMPTY_CELL
          : nodeNameOf(stepNodes, entry.stepRef)}
      </CTableDataCell>
      <CTableDataCell>
        <CBadge color={badge.color}>{badge.text}</CBadge>
      </CTableDataCell>
      <CTableDataCell>
        <ul>
          {entry.reasons.map((code) => (
            <li key={code}>{migrationBlockText(code)}</li>
          ))}
        </ul>
      </CTableDataCell>
    </CTableRow>
  );
}
