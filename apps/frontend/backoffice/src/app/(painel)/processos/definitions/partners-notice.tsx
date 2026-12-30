import { CButton } from '@coreui/react';

import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import type { PartnerData } from '@/shared/api/partner-contract';
import type { PagedList } from '@/shared/hooks/use-paged-list';
import { PanelLink } from '@/shared/ui/panel-link';

/** Onde quem administra o espaço cadastra as empresas e os papéis. */
const PARTNERS_HREF = '/administracao/parceiros';
const MANAGE_WORKSPACE = 'workspace:manage';

function NoPartners() {
  const session = useOptionalSession();
  const canRegister = sessionAllows({ session, permission: MANAGE_WORKSPACE });
  if (canRegister) {
    return (
      <p className="small mb-3">
        {'Nenhuma empresa nem papel cadastrado neste espaço. Cadastre em '}
        <PanelLink href={PARTNERS_HREF}>Parceiros</PanelLink>.
      </p>
    );
  }
  return (
    <p className="small mb-3">
      Nenhuma empresa nem papel cadastrado neste espaço. Quem administra o
      espaço os cadastra em Parceiros.
    </p>
  );
}

export interface PartnersNoticeProps {
  readonly partners: PagedList<PartnerData>;
}

/** O que há com o cadastro de parceiros quando os participantes ainda não podem escolher nele. */
export function PartnersNotice({ partners }: Readonly<PartnersNoticeProps>) {
  const { phase, items, retry } = partners;
  if (phase.kind === 'loading') {
    return (
      <output className="d-block small text-body-secondary mb-3">
        Lendo os parceiros do espaço…
      </output>
    );
  }
  if (phase.kind === 'failed') {
    return (
      <div role="alert" className="alert alert-warning small py-2">
        {`Não foi possível ler os parceiros. ${phase.message} Os que já estão escolhidos continuam no processo. `}
        <CButton
          color="link"
          size="sm"
          className="p-0 align-baseline"
          onClick={retry}
        >
          Tentar de novo
        </CButton>
      </div>
    );
  }
  return items.length === 0 ? <NoPartners /> : null;
}
