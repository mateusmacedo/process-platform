'use client';

import Link from 'next/link';
import type { ComponentProps } from 'react';

import { usePanelHref } from '@/core/session/use-panel-href';

export interface PanelLinkProps
  extends Omit<ComponentProps<typeof Link>, 'href'> {
  readonly href: string;
}

/** O `Link` do Next para uma tela do painel, com o espaço em uso no endereço. */
export function PanelLink({ href, ...props }: Readonly<PanelLinkProps>) {
  const panelHref = usePanelHref();
  return <Link {...props} href={panelHref(href)} />;
}
