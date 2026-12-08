import { CButton } from '@coreui/react';

import type { PagedReading } from './use-read-pages';

/** O que a leitura aos poucos mostra à pessoa, sem os itens. */
export type ReadMoreState = Pick<
  PagedReading<unknown>,
  'phase' | 'hasMore' | 'loadingMore' | 'moreFailure' | 'loadMore' | 'retry'
>;

export interface ReadMoreProps {
  readonly pages: ReadMoreState;
  /** Texto enquanto a primeira página chega, como "Carregando os comentários…". */
  readonly loadingLabel: string;
  /** Botão da página seguinte, como "Carregar mais comentários". */
  readonly moreLabel: string;
  /** Botão da nova tentativa depois da falha, como "Ler os comentários de novo". */
  readonly retryLabel: string;
}

/** O carregando, a falha com nova tentativa e o botão da página seguinte de uma leitura aos poucos. */
export function ReadMore({
  pages,
  loadingLabel,
  moreLabel,
  retryLabel,
}: Readonly<ReadMoreProps>) {
  const { phase } = pages;
  if (phase.kind === 'loading') {
    return (
      <output className="d-block small text-body-secondary mb-2">
        {loadingLabel}
      </output>
    );
  }
  return (
    <>
      {phase.kind === 'failed' ? (
        <div className="d-flex align-items-center gap-2 mb-2" role="alert">
          <span className="small text-danger">{phase.message}</span>
          <CButton
            type="button"
            color="secondary"
            variant="outline"
            size="sm"
            onClick={pages.retry}
          >
            {retryLabel}
          </CButton>
        </div>
      ) : null}
      {pages.hasMore ? (
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          className="mb-2"
          disabled={pages.loadingMore}
          onClick={pages.loadMore}
        >
          {moreLabel}
        </CButton>
      ) : null}
      {pages.moreFailure ? (
        <p className="small text-danger mb-2" role="alert">
          {pages.moreFailure}
        </p>
      ) : null}
    </>
  );
}
