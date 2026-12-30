'use client';

import {
  CCloseButton,
  CSidebar,
  CSidebarBrand,
  CSidebarFooter,
  CSidebarHeader,
  CSidebarToggler,
} from '@coreui/react';
import { type FocusEvent, Suspense, useMemo, useState } from 'react';

import { useAppConfig } from '@/core/config/app-config-context';
import { lacksWorkspace } from '@/core/session/no-workspace';
import type { Session } from '@/core/session/session';
import { useSession } from '@/core/session/session-context';
import { BrandLogo, BrandSignet } from '@/icons/brand';
import { PanelLink } from '@/shared/ui/panel-link';

import { AppSidebarNav } from './app-sidebar-nav';
import {
  buildNav,
  buildNavWithoutWorkspace,
  type NavItem,
  navItems,
} from './nav';
import { useShell } from './shell-context';

/**
 * O foco chegou pelo teclado, e não por um clique.
 *
 * WHY: o navegador que não conhece `:focus-visible` recusa o seletor. Aí o foco conta como de teclado: o menu aberto
 * a mais é melhor que o item fora de alcance.
 */
function focusedByKeyboard(target: Element): boolean {
  try {
    return target.matches(':focus-visible');
  } catch {
    return true;
  }
}

/** Quem não tem workspace não vê item nenhum: toda rota do painel o devolveria para a página sem acesso. */
function navFor(session: Session): readonly NavItem[] {
  if (lacksWorkspace(session)) {
    return [];
  }
  if (session.refusedWorkspaceId !== undefined) {
    return buildNavWithoutWorkspace(navItems, session.platformAdmin);
  }
  return buildNav(navItems, session.permissions, session.platformAdmin);
}

interface KeyboardFocusWithin {
  readonly keyboardInside: boolean;
  readonly handleFocus: (event: FocusEvent<HTMLElement>) => void;
  readonly handleBlur: (event: FocusEvent<HTMLElement>) => void;
}

/**
 * Diz se o foco do teclado está dentro do menu e devolve os tratadores de foco e de saída que mantêm essa resposta.
 *
 * WHY: estreito, o menu só mostra os filhos de um grupo com o ponteiro em cima dele. Quem navega pelo teclado não tem
 * ponteiro, então o menu fica inteiro enquanto o foco do teclado está nele e volta a estreitar quando sai.
 */
function useKeyboardFocusWithin(): KeyboardFocusWithin {
  const [keyboardInside, setKeyboardInside] = useState(false);

  function handleFocus(event: FocusEvent<HTMLElement>) {
    if (focusedByKeyboard(event.target)) {
      setKeyboardInside(true);
    }
  }

  function handleBlur(event: FocusEvent<HTMLElement>) {
    if (!event.currentTarget.contains(event.relatedTarget)) {
      setKeyboardInside(false);
    }
  }

  return { keyboardInside, handleFocus, handleBlur };
}

interface HomeLinkProps {
  readonly label: string;
  readonly name: string;
}

function HomeLink({ label, name }: Readonly<HomeLinkProps>) {
  return (
    <CSidebarBrand aria-label={label} as={PanelLink} href="/">
      <BrandLogo name={name} />
      <BrandSignet />
    </CSidebarBrand>
  );
}

function PanelHomeLink() {
  const { appName } = useAppConfig();
  return <HomeLink label={appName} name={appName} />;
}

/**
 * Menu lateral escuro e fixo, com a marca, os itens que a sessão libera e o botão que estreita o menu no desktop.
 *
 * WHY: o `<nav>` (`as="nav"`) dá ao menu o papel `navigation`, para leitor de tela e para o e2e acharem o menu sem
 * depender do id.
 */
export function AppSidebar() {
  const {
    sidebarVisible,
    setSidebarVisible,
    sidebarUnfoldable,
    toggleSidebarUnfoldable,
  } = useShell();
  const session = useSession();
  const items = useMemo(() => navFor(session), [session]);
  const { keyboardInside, handleFocus, handleBlur } = useKeyboardFocusWithin();

  return (
    <CSidebar
      aria-label="Menu lateral"
      as="nav"
      className="border-end d-print-none"
      colorScheme="dark"
      id="sidebar"
      onBlur={handleBlur}
      onFocus={handleFocus}
      onVisibleChange={setSidebarVisible}
      position="fixed"
      unfoldable={sidebarUnfoldable && !keyboardInside}
      visible={sidebarVisible}
    >
      <CSidebarHeader className="border-bottom">
        <Suspense fallback={<HomeLink label="Início" name="" />}>
          <PanelHomeLink />
        </Suspense>
        <CCloseButton
          aria-label="Fechar o menu lateral"
          className="d-lg-none"
          dark
          onClick={() => setSidebarVisible(false)}
        />
      </CSidebarHeader>
      <AppSidebarNav items={items} />
      <CSidebarFooter className="border-top d-none d-lg-flex">
        <CSidebarToggler
          aria-label="Recolher ou expandir o menu lateral"
          onClick={toggleSidebarUnfoldable}
        />
      </CSidebarFooter>
    </CSidebar>
  );
}
