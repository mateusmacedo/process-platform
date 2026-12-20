import { CButton } from '@coreui/react';

export interface ReportPagerProps {
  readonly page: number;
  readonly pageCount: number;
  readonly onPage: (page: number) => void;
}

/** Anterior e próxima do relatório; some quando cabe tudo numa página. */
export function ReportPager(props: Readonly<ReportPagerProps>) {
  const { page, pageCount, onPage } = props;
  if (pageCount <= 1) {
    return null;
  }
  return (
    <nav aria-label="Páginas do relatório" className="d-flex gap-3 my-3">
      <CButton
        color="secondary"
        variant="outline"
        disabled={page === 0}
        onClick={() => onPage(page - 1)}
      >
        Anterior
      </CButton>
      <span className="align-self-center">
        Página {page + 1} de {pageCount}
      </span>
      <CButton
        color="secondary"
        variant="outline"
        disabled={page >= pageCount - 1}
        onClick={() => onPage(page + 1)}
      >
        Próxima
      </CButton>
    </nav>
  );
}
