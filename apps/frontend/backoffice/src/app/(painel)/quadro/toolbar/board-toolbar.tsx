import { cilInbox, cilSettings } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton } from '@coreui/react';

import { HiddenLanes, type HiddenLanesProps } from './hidden-lanes';
import { HierarchySelect, type HierarchySelectProps } from './hierarchy-select';
import { LabelFilter, type LabelFilterProps } from './label-filter';
import { SearchBox, type SearchBoxProps } from './search-box';
import { TypeFilter, type TypeFilterProps } from './type-filter';
import { ViewSwitch, type ViewSwitchProps } from './view-switch';

export interface BoardToolbarProps {
  readonly instructionsId: string;
  readonly search: SearchBoxProps;
  readonly filter: LabelFilterProps;
  readonly typeFilter: TypeFilterProps;
  readonly hierarchy: HierarchySelectProps;
  readonly view: ViewSwitchProps;
  readonly hiddenLanes: HiddenLanesProps;
  readonly archivedCount: number;
  /** O arquivo tem mais do que já foi lido: a contagem ganha um "+". */
  readonly archivedMore?: boolean;
  readonly onOpenArchive: () => void;
  /** Sem ela, o quadro não tem configuração na tela. */
  readonly onOpenSettings?: () => void;
}

/** Barra do quadro: busca, filtros e visão à esquerda, ações gerais à direita, e as instruções de uso. */
export function BoardToolbar({
  instructionsId,
  search,
  filter,
  typeFilter,
  hierarchy,
  view,
  hiddenLanes,
  archivedCount,
  archivedMore = false,
  onOpenArchive,
  onOpenSettings,
}: Readonly<BoardToolbarProps>) {
  return (
    <div className="mb-2">
      <div className="d-flex flex-wrap align-items-center gap-2 mb-2">
        <SearchBox {...search} />
        <LabelFilter {...filter} />
        <TypeFilter {...typeFilter} />
        <HierarchySelect {...hierarchy} />
        <ViewSwitch {...view} />
        <div className="d-flex flex-wrap gap-2 ms-auto">
          <HiddenLanes {...hiddenLanes} />
          <CButton
            type="button"
            color="secondary"
            variant="outline"
            size="sm"
            data-board-archive=""
            onClick={onOpenArchive}
          >
            <CIcon icon={cilInbox} aria-hidden="true" className="me-1" />
            Arquivados ({archivedCount}
            {archivedMore ? '+' : ''})
          </CButton>
          {onOpenSettings ? (
            <CButton
              type="button"
              color="secondary"
              variant="outline"
              size="sm"
              data-board-settings=""
              onClick={onOpenSettings}
            >
              <CIcon icon={cilSettings} aria-hidden="true" className="me-1" />
              Configurar quadro
            </CButton>
          ) : null}
        </div>
      </div>
      <p id={instructionsId} className="small text-body-secondary mb-0">
        Arraste os cards entre as colunas e as colunas pela alça do cabeçalho.
        Pelo teclado, use as alças: Espaço ou Enter para pegar e soltar, as
        setas para mover e Esc para cancelar. Clique no card para ver os
        detalhes. Atalho: / busca.
      </p>
    </div>
  );
}
