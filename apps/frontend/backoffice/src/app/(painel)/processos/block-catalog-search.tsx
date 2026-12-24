import { cilSearch } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CFormInput, CInputGroup, CInputGroupText } from '@coreui/react';

export interface BlockCatalogSearchProps {
  readonly query: string;
  readonly matchCount: number;
  readonly onChange: (query: string) => void;
}

/**
 * O campo "Buscar bloco" da biblioteca e do seletor, com o aviso de busca sem resultado.
 *
 * WHY: a região do aviso fica montada mesmo vazia, porque o leitor de tela só anuncia o que muda numa região que já
 * existe.
 */
export function BlockCatalogSearch({
  query,
  matchCount,
  onChange,
}: Readonly<BlockCatalogSearchProps>) {
  const notFound = query.trim() !== '' && matchCount === 0;
  return (
    <div className="mb-3">
      <CInputGroup size="sm">
        <CInputGroupText>
          <CIcon icon={cilSearch} aria-hidden="true" />
        </CInputGroupText>
        <CFormInput
          type="search"
          aria-label="Buscar bloco"
          value={query}
          onChange={(event) => onChange(event.target.value)}
        />
      </CInputGroup>
      <output className="d-block small text-body-secondary mt-1">
        {notFound ? 'Nenhum bloco encontrado.' : null}
      </output>
    </div>
  );
}
