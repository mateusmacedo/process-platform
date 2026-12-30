'use client';

import { CBreadcrumb, CBreadcrumbItem } from '@coreui/react';
import { usePathname } from 'next/navigation';

import { PanelLink } from '@/shared/ui/panel-link';

import { breadcrumbs } from './breadcrumbs';
import { routeTitles } from './routes';

export function AppBreadcrumb() {
  const crumbs = breadcrumbs(usePathname(), routeTitles);

  return (
    <CBreadcrumb className="my-0">
      {crumbs.map((crumb, index) => {
        const last = index === crumbs.length - 1;
        return (
          <CBreadcrumbItem active={last} key={crumb.href}>
            {last ? (
              crumb.label
            ) : (
              <PanelLink href={crumb.href}>{crumb.label}</PanelLink>
            )}
          </CBreadcrumbItem>
        );
      })}
    </CBreadcrumb>
  );
}
