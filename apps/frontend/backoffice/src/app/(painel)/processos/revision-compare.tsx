import { CButton, CFormSelect } from '@coreui/react';
import { type ReactNode, useId, useState } from 'react';

import type { ProcessVersion } from '@/shared/process/catalog';

import { parseDocument } from './model/draft';
import {
  isSameRevision,
  type RevisionChange,
  type RevisionDiff,
  revisionDiff,
} from './model/revision-diff';

/** Valor do rascunho salvo no seletor; as versões usam o número delas. */
const DRAFT = 'draft';

const CHANGE_TEXT: Readonly<Record<RevisionChange, string>> = {
  added: 'Acrescentado',
  removed: 'Removido',
  changed: 'Alterado',
};

const CHANGE_CLASS: Readonly<Record<RevisionChange, string>> = {
  added: 'text-bg-success',
  removed: 'text-bg-danger',
  changed: 'text-bg-warning',
};

interface Revision {
  readonly value: string;
  readonly label: string;
  readonly text: string;
}

interface RevisionsParams {
  readonly versions: readonly ProcessVersion[];
  readonly draftText: string | null;
}

/** As revisões que dá para comparar: as versões publicadas, da mais antiga para a mais nova, e o rascunho salvo. */
function revisionsOf({ versions, draftText }: RevisionsParams): Revision[] {
  const ordered = [...versions].sort((a, b) => a.version - b.version);
  const revisions: Revision[] = ordered.map((version) => ({
    value: String(version.version),
    label: `Versão ${version.version}`,
    text: version.documentText,
  }));
  if (draftText !== null) {
    revisions.push({ value: DRAFT, label: 'Rascunho salvo', text: draftText });
  }
  return revisions;
}

interface ChangeBadgeProps {
  readonly change: RevisionChange;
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
  readonly diff: RevisionDiff;
}

/** O que mudou: blocos, conexões e raias, cada um com o tipo da mudança. */
function DiffView({ diff }: Readonly<DiffViewProps>) {
  if (isSameRevision(diff)) {
    return (
      <p role="status" className="small mt-3 mb-0">
        As duas revisões têm o mesmo processo. Mudanças só de posição ou de
        largura não contam.
      </p>
    );
  }
  return (
    <div role="status">
      <DiffSection title="Blocos" count={diff.blocks.length}>
        {diff.blocks.map((block) => (
          <li key={block.nodeId}>
            <ChangeBadge change={block.change} />
            <strong>{block.name}</strong>
            <span className="text-body-secondary">{` · ${block.kindLabel}`}</span>
            {block.fields.length > 0 ? (
              <span className="d-block text-body-secondary">
                {`Mudou: ${block.fields.join(', ')}`}
              </span>
            ) : null}
          </li>
        ))}
      </DiffSection>
      <DiffSection title="Conexões" count={diff.connections.length}>
        {diff.connections.map((connection) => (
          <li key={connection.edgeId}>
            <ChangeBadge change={connection.change} />
            {connection.description}
          </li>
        ))}
      </DiffSection>
      <DiffSection title="Raias" count={diff.lanes.length}>
        {diff.lanes.map((lane) => (
          <li key={lane.laneId}>
            <ChangeBadge change={lane.change} />
            {lane.previousName
              ? `${lane.previousName} → ${lane.name}`
              : lane.name}
          </li>
        ))}
      </DiffSection>
    </div>
  );
}

type Comparison =
  | { readonly kind: 'diff'; readonly diff: RevisionDiff }
  | { readonly kind: 'unreadable' };

export interface RevisionCompareProps {
  readonly versions: readonly ProcessVersion[];
  /** Texto do rascunho salvo; `null` quando nada foi salvo. */
  readonly draftText: string | null;
}

/**
 * Compara duas revisões do processo: duas versões publicadas, ou uma versão e o rascunho salvo. Por padrão, a última
 * versão com o rascunho, ou as duas últimas versões quando não há rascunho.
 */
export function RevisionCompare({
  versions,
  draftText,
}: Readonly<RevisionCompareProps>) {
  const id = useId();
  const revisions = revisionsOf({ versions, draftText });
  const last = revisions.length - 1;
  const [fromValue, setFromValue] = useState(revisions[last - 1]?.value ?? '');
  const [toValue, setToValue] = useState(revisions[last]?.value ?? '');
  const [comparison, setComparison] = useState<Comparison | null>(null);
  const [open, setOpen] = useState(false);

  if (revisions.length < 2) {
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

  function compare() {
    const from = revisions.find((revision) => revision.value === fromValue);
    const to = revisions.find((revision) => revision.value === toValue);
    const before = from ? parseDocument(from.text) : null;
    const after = to ? parseDocument(to.text) : null;
    if (before === null || after === null) {
      setComparison({ kind: 'unreadable' });
      return;
    }
    setComparison({
      kind: 'diff',
      diff: revisionDiff({ before: before.document, after: after.document }),
    });
  }

  return (
    <section aria-labelledby={`${id}-title`} className="mt-3">
      <h3 id={`${id}-title`} className="h6">
        Comparar revisões
      </h3>
      <div className="d-flex flex-wrap align-items-end gap-2">
        <CFormSelect
          size="sm"
          className="w-auto"
          id={`${id}-from`}
          label="Comparar"
          value={fromValue}
          onChange={(event) => {
            setFromValue(event.target.value);
            setComparison(null);
          }}
        >
          {revisions.map((revision) => (
            <option key={revision.value} value={revision.value}>
              {revision.label}
            </option>
          ))}
        </CFormSelect>
        <CFormSelect
          size="sm"
          className="w-auto"
          id={`${id}-to`}
          label="com"
          value={toValue}
          onChange={(event) => {
            setToValue(event.target.value);
            setComparison(null);
          }}
        >
          {revisions.map((revision) => (
            <option key={revision.value} value={revision.value}>
              {revision.label}
            </option>
          ))}
        </CFormSelect>
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          type="button"
          disabled={fromValue === toValue}
          onClick={compare}
        >
          Comparar
        </CButton>
      </div>
      {comparison?.kind === 'unreadable' ? (
        <p role="alert" className="small text-danger mt-3 mb-0">
          Não foi possível ler uma das revisões.
        </p>
      ) : null}
      {comparison?.kind === 'diff' ? <DiffView diff={comparison.diff} /> : null}
    </section>
  );
}
