import { CButton, CSpinner } from '@coreui/react';

import type { LanePage } from './model/board';

export interface LanePageStateProps {
  readonly page: LanePage;
  /** Nome da coluna, para o rótulo do botão e do aviso. */
  readonly laneTitle: string;
  readonly onLoadMore: () => void;
}

/** Pé da leitura paginada da coluna: lendo, "Carregar mais" quando há outra página, ou a falha com nova tentativa. */
export function LanePageState({
  page,
  laneTitle,
  onLoadMore,
}: Readonly<LanePageStateProps>) {
  if (page.kind === 'loading') {
    return (
      <div
        className="d-flex justify-content-center align-items-center gap-2 small text-body-secondary py-2"
        role="status"
      >
        <CSpinner size="sm" aria-hidden="true" />
        {`Carregando os cards de ${laneTitle}…`}
      </div>
    );
  }
  if (page.kind === 'failed') {
    return (
      <div className="d-grid gap-2 py-2" role="alert">
        <p className="small text-danger text-center mb-0">{page.message}</p>
        <CButton
          type="button"
          color="danger"
          variant="outline"
          size="sm"
          aria-label={`Tentar de novo os cards de ${laneTitle}`}
          onClick={onLoadMore}
        >
          Tentar de novo
        </CButton>
      </div>
    );
  }
  if (!page.hasMore) {
    return null;
  }
  return (
    <div className="d-grid pt-2">
      <CButton
        type="button"
        color="secondary"
        variant="ghost"
        size="sm"
        aria-label={`Carregar mais cards de ${laneTitle}`}
        onClick={onLoadMore}
      >
        Carregar mais
      </CButton>
    </div>
  );
}
