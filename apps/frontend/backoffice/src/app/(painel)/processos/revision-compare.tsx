import { CButton, CFormSelect } from '@coreui/react';
import { type ReactNode, useId, useState } from 'react';

import type { VersionSummary } from '@/shared/api/process-contract';

import {
  type ComparisonChange,
  type ComparisonView,
  isUnchanged,
} from './comparison-view';
import type { ProcessSource } from './use-process-versions';
import { DRAFT_SIDE, useRevisionComparison } from './use-revision-comparison';

const CHANGE_TEXT: Readonly<Record<ComparisonChange, string>> = {
  added: 'Acrescentado',
  removed: 'Removido',
  changed: 'Alterado',
};

const CHANGE_CLASS: Readonly<Record<ComparisonChange, string>> = {
  added: 'text-bg-success',
  removed: 'text-bg-danger',
  changed: 'text-bg-warning',
};

interface Side {
  readonly value: string;
  readonly label: string;
}

/** Os lados que dá para comparar: as versões publicadas, da mais antiga para a mais nova, e o rascunho salvo. */
function sidesOf(versions: readonly VersionSummary[]): Side[] {
  const ordered = [...versions].sort((a, b) => a.number - b.number);
  const sides: Side[] = ordered.map((version) => ({
    value: String(version.number),
    label: version.active
      ? `Versão ${version.number}`
      : `Versão ${version.number} (desativada)`,
  }));
  sides.push({ value: DRAFT_SIDE, label: 'Rascunho salvo' });
  return sides;
}

interface ChangeBadgeProps {
  readonly change: ComparisonChange;
}

function ChangeBadge({ change }: Readonly<ChangeBadgeProps>) {
  return (
    <span className={`badge ${CHANGE_CLASS[change]} me-2`}>
      {CHANGE_TEXT[change]}
    </span>
  );
}

interface DiffSectionProps {
  readonly title: string;
  readonly children: ReactNode;
  readonly count: number;
}

function DiffSection({ title, children, count }: Readonly<DiffSectionProps>) {
  const titleId = useId();
  if (count === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId}>
      <h4 id={titleId} className="h6 mt-3">
        {`${title} (${count})`}
      </h4>
      <ul className="list-unstyled d-grid gap-1 small mb-0">{children}</ul>
    </section>
  );
}

interface DiffViewProps {
  readonly view: ComparisonView;
}

/** O que mudou: blocos, conexões e definições, cada um com o tipo da mudança. */
export function DiffView({ view }: Readonly<DiffViewProps>) {
  if (isUnchanged(view)) {
    return (
      <output className="d-block small mt-3">
        As duas revisões têm o mesmo processo. Mudanças só de posição ou de
        largura não contam.
      </output>
    );
  }
  return (
    <div role="status">
      <DiffSection title="Blocos" count={view.blocks.length}>
        {view.blocks.map((block) => (
          <li key={`${block.change}:${block.nodeId}`}>
            <ChangeBadge change={block.change} />
            <strong>{block.name}</strong>
            {block.kindLabel === '' ? null : (
              <span className="text-body-secondary">{` · ${block.kindLabel}`}</span>
            )}
            {block.fields.length > 0 ? (
              <span className="d-block text-body-secondary">
                {`Mudou: ${block.fields.join(', ')}`}
              </span>
            ) : null}
          </li>
        ))}
      </DiffSection>
      <DiffSection title="Conexões" count={view.connections.length}>
        {view.connections.map((connection) => (
          <li key={`${connection.change}:${connection.edgeId}`}>
            <ChangeBadge change={connection.change} />
            {connection.description}
          </li>
        ))}
      </DiffSection>
      <DiffSection title="Definições" count={view.declarations.length}>
        {view.declarations.map((declaration) => (
          <li key={`${declaration.change}:${declaration.declarationId}`}>
            <ChangeBadge change={declaration.change} />
            <strong>{declaration.name}</strong>
            {declaration.kindLabel === '' ? null : (
              <span className="text-body-secondary">
                {` · ${declaration.kindLabel}`}
              </span>
            )}
          </li>
        ))}
      </DiffSection>
    </div>
  );
}

export interface RevisionCompareProps {
  readonly source: ProcessSource | null;
  readonly processId: string;
  readonly versions: readonly VersionSummary[];
}

interface SideSelectProps {
  readonly id: string;
  readonly label: string;
  readonly value: string;
  readonly sides: readonly Side[];
  readonly onChange: (value: string) => void;
}

function SideSelect({
  id,
  label,
  value,
  sides,
  onChange,
}: Readonly<SideSelectProps>) {
  return (
    <CFormSelect
      size="sm"
      className="w-auto"
      id={id}
      label={label}
      value={value}
      onChange={(event) => onChange(event.target.value)}
    >
      {sides.map((side) => (
        <option key={side.value} value={side.value}>
          {side.label}
        </option>
      ))}
    </CFormSelect>
  );
}

/**
 * Compara duas revisões do processo pelo serviço: duas versões publicadas, ou uma versão e o rascunho salvo. Por
 * padrão, a última versão com o rascunho.
 */
export function RevisionCompare({
  source,
  processId,
  versions,
}: Readonly<RevisionCompareProps>) {
  const id = useId();
  const sides = sidesOf(versions);
  const last = sides.length - 1;
  const [fromValue, setFromValue] = useState(sides[last - 1]?.value ?? '');
  const [toValue, setToValue] = useState(sides[last]?.value ?? '');
  const [open, setOpen] = useState(false);
  const { reading, compare, reset } = useRevisionComparison({
    source,
    processId,
  });

  if (versions.length === 0) {
    return null;
  }
  if (!open) {
    return (
      <CButton
        color="secondary"
        variant="outline"
        size="sm"
        type="button"
        className="mt-3"
        onClick={() => setOpen(true)}
      >
        Comparar revisões
      </CButton>
    );
  }

  return (
    <section aria-labelledby={`${id}-title`} className="mt-3">
      <h3 id={`${id}-title`} className="h6">
        Comparar revisões
      </h3>
      <div className="d-flex flex-wrap align-items-end gap-2">
        <SideSelect
          id={`${id}-from`}
          label="Comparar"
          value={fromValue}
          sides={sides}
          onChange={(value) => {
            setFromValue(value);
            reset();
          }}
        />
        <SideSelect
          id={`${id}-to`}
          label="com"
          value={toValue}
          sides={sides}
          onChange={(value) => {
            setToValue(value);
            reset();
          }}
        />
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          type="button"
          disabled={fromValue === toValue || reading.kind === 'comparing'}
          onClick={() => {
            void compare({ from: fromValue, to: toValue });
          }}
        >
          Comparar
        </CButton>
      </div>
      {reading.kind === 'comparing' ? (
        <output className="d-block small text-body-secondary mt-3">
          Comparando as revisões…
        </output>
      ) : null}
      {reading.kind === 'failed' ? (
        <p role="alert" className="small text-danger mt-3 mb-0">
          {reading.message}
        </p>
      ) : null}
      {reading.kind === 'ready' ? <DiffView view={reading.view} /> : null}
    </section>
  );
}
