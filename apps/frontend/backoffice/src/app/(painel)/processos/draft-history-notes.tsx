import { CButton } from '@coreui/react';

import { DiffView } from './revision-compare';
import type { ComparisonReading } from './use-revision-comparison';

interface StaleDraftProps {
  readonly unsaved: boolean;
  readonly onReload: () => void;
}

/** O rascunho gravado por fora da janela: oferece relê-lo, com o aviso do que se perde. */
export function StaleDraft({ unsaved, onReload }: Readonly<StaleDraftProps>) {
  return (
    <div>
      {unsaved ? (
        <p className="small mb-1">
          Recarregar descarta a alteração desta tela que ainda não foi gravada.
        </p>
      ) : null}
      <CButton color="primary" size="sm" type="button" onClick={onReload}>
        Recarregar o rascunho
      </CButton>
    </div>
  );
}

interface RestoreConfirmProps {
  readonly number: number;
  readonly unsaved: boolean;
  readonly onConfirm: () => void;
  readonly onCancel: () => void;
}

export function RestoreConfirm({
  number,
  unsaved,
  onConfirm,
  onCancel,
}: Readonly<RestoreConfirmProps>) {
  return (
    <div className="alert alert-warning small py-2 mb-0">
      <p className="mb-2">
        O rascunho volta a ser o da revisão {number}.
        {unsaved
          ? ' A alteração desta tela que ainda não foi gravada será perdida.'
          : ''}
      </p>
      <CButton
        color="warning"
        size="sm"
        type="button"
        className="me-2"
        onClick={onConfirm}
      >
        Voltar à revisão
      </CButton>
      <CButton color="secondary" size="sm" type="button" onClick={onCancel}>
        Cancelar
      </CButton>
    </div>
  );
}

interface ComparisonNoteProps {
  readonly reading: ComparisonReading;
}

export function ComparisonNote({ reading }: Readonly<ComparisonNoteProps>) {
  if (reading.kind === 'comparing') {
    return <output className="d-block small">Comparando…</output>;
  }
  if (reading.kind === 'failed') {
    return (
      <p role="alert" className="small text-danger mb-0">
        {reading.message}
      </p>
    );
  }
  return reading.kind === 'ready' ? <DiffView view={reading.view} /> : null;
}
