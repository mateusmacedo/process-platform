import Link from 'next/link';

import type { BoardCard } from '../model/board';
import { useRunDiagram } from '../use-run-diagram';

export interface ProcessDiagramLinkProps {
  /** Card dono da execução. */
  readonly card: BoardCard;
}

/**
 * Link "Ver diagrama": abre a página que desenha o processo com a etapa atual marcada. O diagrama mora em outra rota,
 * então aqui só fica o link; a espera pela gravação do quadro está em `useRunDiagram`.
 */
export function ProcessDiagramLink({
  card,
}: Readonly<ProcessDiagramLinkProps>) {
  const diagram = useRunDiagram({ card });

  return (
    <div>
      <Link
        href={diagram.href}
        // NOTE: a página do diagrama é pesada e rara; o painel do card não a busca antes do clique.
        prefetch={false}
        aria-disabled={diagram.waiting ? true : undefined}
        onClick={diagram.onClick}
        onAuxClick={diagram.onAuxClick}
      >
        Ver diagrama
      </Link>
      <output className="small text-body-secondary ms-2">
        {diagram.waiting ? 'Gravando o quadro antes de abrir…' : null}
      </output>
      {diagram.failure ? (
        <p role="alert" className="small text-danger mb-0">
          {diagram.failure}
        </p>
      ) : null}
    </div>
  );
}
