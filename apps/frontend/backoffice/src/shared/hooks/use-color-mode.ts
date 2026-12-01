import { useCallback, useEffect, useState } from 'react';

export type ColorMode = 'light' | 'dark' | 'auto';

const DARK_SCHEME_QUERY = '(prefers-color-scheme: dark)';

function isColorMode(value: string | null): value is ColorMode {
  return value === 'light' || value === 'dark' || value === 'auto';
}

/**
 * WHY: armazenamento bloqueado ou indisponível (modo privado, política do navegador, render no servidor) não pode
 * derrubar o cabeçalho; sem escolha salva o tema segue o sistema.
 */
function readStoredMode(storageKey: string): ColorMode {
  try {
    const stored = window.localStorage.getItem(storageKey);
    return isColorMode(stored) ? stored : 'auto';
  } catch {
    return 'auto';
  }
}

/**
 * WHY: com o armazenamento cheio ou bloqueado, a escolha vale só nesta sessão da página, guardada no estado do hook;
 * perdê-la ao recarregar é melhor do que quebrar a troca de tema.
 */
function writeStoredMode(storageKey: string, mode: ColorMode): void {
  try {
    window.localStorage.setItem(storageKey, mode);
  } catch {}
}

function resolveTheme(mode: ColorMode): 'light' | 'dark' {
  if (mode !== 'auto') {
    return mode;
  }
  return window.matchMedia(DARK_SCHEME_QUERY).matches ? 'dark' : 'light';
}

/**
 * NOTE: os gráficos do CoreUI escutam este evento para se repintar; o `useColorModes` do CoreUI também o dispara.
 */
function dispatchColorSchemeChange(): void {
  document.documentElement.dispatchEvent(new Event('ColorSchemeChange'));
}

function applyColorMode(mode: ColorMode): void {
  document.documentElement.dataset.coreuiTheme = resolveTheme(mode);
  dispatchColorSchemeChange();
}

export interface UseColorModeResult {
  readonly colorMode: ColorMode;
  readonly setColorMode: (mode: ColorMode) => void;
}

/**
 * Tema do painel (claro, escuro ou automático), guardado no `localStorage` sob `storageKey`. Sem escolha salva o modo
 * é `auto` e acompanha o sistema, como o script de bootstrap de `layout/color-mode.ts`. A escolha só é salva quando
 * a pessoa troca o tema.
 */
export function useColorMode(storageKey: string): UseColorModeResult {
  const [colorMode, setColorMode] = useState<ColorMode>(() =>
    readStoredMode(storageKey),
  );

  useEffect(() => {
    applyColorMode(colorMode);
    if (colorMode !== 'auto') {
      return;
    }
    const systemScheme = window.matchMedia(DARK_SCHEME_QUERY);
    const followSystem = () => applyColorMode('auto');
    systemScheme.addEventListener('change', followSystem);
    return () => systemScheme.removeEventListener('change', followSystem);
  }, [colorMode]);

  const selectColorMode = useCallback(
    (mode: ColorMode) => {
      setColorMode(mode);
      writeStoredMode(storageKey, mode);
    },
    [storageKey],
  );

  return { colorMode, setColorMode: selectColorMode };
}
