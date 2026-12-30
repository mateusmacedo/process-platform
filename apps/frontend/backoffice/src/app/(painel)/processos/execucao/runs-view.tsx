'use client';

import { useSearchParams } from 'next/navigation';
import { type RefObject, useEffect, useRef } from 'react';

import { useIsClient } from '@/shared/hooks/use-is-client';
import {
  RUN_PARAM,
  RUNS_HREF,
  runDiagramHref,
} from '@/shared/process/run-links';
import { PanelLink } from '@/shared/ui/panel-link';
import { LoadingState } from '@/shared/ui/states';

import { RunDiagram, type RunLinks } from './run-diagram';
import { RunList } from './run-list';

const LIST_TITLE = 'Execuções';

interface RunHeaderProps {
  readonly headingRef: RefObject<HTMLHeadingElement | null>;
  /** Os vínculos da execução mostrada: a mãe (quando é filha) e as de origem e destino da migração. */
  readonly links: RunLinks;
}

/** O título da execução, com os links da execução mãe, da origem e do destino da migração, e o da lista. */
function RunHeader({ headingRef, links }: Readonly<RunHeaderProps>) {
  return (
    <div className="d-flex flex-wrap align-items-center justify-content-between gap-2 mb-2">
      <h1 ref={headingRef} tabIndex={-1} className="h4 mb-0">
        Execução do processo
      </h1>
      <span className="d-flex flex-wrap gap-3">
        {links.parentRunId === null ? null : (
          <PanelLink href={runDiagramHref(links.parentRunId)}>
            Execução mãe
          </PanelLink>
        )}
        {links.migratedFrom === null ? null : (
          <PanelLink href={runDiagramHref(links.migratedFrom)}>
            {links.migratedFromVersion === null
              ? 'Migrada de outra execução'
              : `Migrada da versão ${links.migratedFromVersion}`}
          </PanelLink>
        )}
        {links.migratedTo === null ? null : (
          <PanelLink href={runDiagramHref(links.migratedTo)}>
            {links.migratedToVersion === null
              ? 'Migrada para outra execução'
              : `Migrada para a versão ${links.migratedToVersion}`}
          </PanelLink>
        )}
        <PanelLink href={RUNS_HREF}>Todas as execuções</PanelLink>
      </span>
    </div>
  );
}

/**
 * A lista ou o diagrama, conforme o endereço de agora; acompanha a troca do endereço sem recarregar a página.
 *
 * WHY: na troca entre a lista e o diagrama, o link acionado sai da tela e o título da aba continua o mesmo: nem o foco
 * nem o anúncio de rota contam que a tela trocou. O foco no título conta, e a leitura segue dali.
 *
 * WHY: o diagrama lê o endereço ao montar; a chave o monta de novo quando o endereço passa a pedir outra execução.
 */
function RunsByAddress() {
  const runId = useSearchParams().get(RUN_PARAM) || null;
  const headingRef = useRef<HTMLHeadingElement>(null);
  const shownRun = useRef(runId);

  useEffect(() => {
    if (shownRun.current === runId) {
      return;
    }
    shownRun.current = runId;
    headingRef.current?.focus();
  }, [runId]);

  if (runId === null) {
    return (
      <>
        <h1 ref={headingRef} tabIndex={-1} className="h4 mb-2">
          {LIST_TITLE}
        </h1>
        <RunList />
      </>
    );
  }
  return (
    <RunDiagram
      key={runId}
      runId={runId}
      renderHeader={(links) => (
        <RunHeader headingRef={headingRef} links={links} />
      )}
    />
  );
}

/**
 * Página das execuções. Sem a execução no endereço (`?run=`), que é como o menu a abre, mostra a lista das execuções do
 * workspace; com ela, o diagrama daquela execução, o link de volta para a lista e, quando ela é filha, o da execução mãe.
 *
 * WHY: o servidor não conhece o endereço completo, e ler o endereço na renderização dele tiraria a rota do build
 * estático. Por isso a primeira renderização é só o carregamento, e o endereço é lido no navegador.
 */
export function RunsView() {
  const isClient = useIsClient();

  if (!isClient) {
    return (
      <>
        <h1 className="h4 mb-2">{LIST_TITLE}</h1>
        <LoadingState label="Carregando…" rows={3} />
      </>
    );
  }
  return <RunsByAddress />;
}
