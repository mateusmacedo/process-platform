import { render, renderHook } from '@testing-library/react';
import { Activity, type ReactNode } from 'react';

import {
  type SwitchGuard,
  SwitchGuardProvider,
  type SwitchGuardRegistry,
  useSwitchGuard,
  useSwitchGuards,
} from './switch-guards';

interface GuardedProps {
  readonly guard: SwitchGuard;
}

function Guarded({ guard }: Readonly<GuardedProps>) {
  useSwitchGuard(guard);
  return null;
}

interface Screens {
  readonly guards: readonly SwitchGuard[];
  readonly hidden?: boolean;
}

let registry: SwitchGuardRegistry | null = null;

function Probe() {
  registry = useSwitchGuards();
  return null;
}

function tree({ guards, hidden = false }: Screens): ReactNode {
  return (
    <SwitchGuardProvider>
      <Probe />
      <Activity mode={hidden ? 'hidden' : 'visible'}>
        {guards.map((guard, index) => (
          // biome-ignore lint/suspicious/noArrayIndexKey: a posição é a identidade da tela neste teste
          <Guarded guard={guard} key={index} />
        ))}
      </Activity>
    </SwitchGuardProvider>
  );
}

const CLEAN: SwitchGuard = { hasChanges: false };
const DIRTY: SwitchGuard = { hasChanges: true };

describe('useSwitchGuard', () => {
  it('entrega só as telas com alteração pendente', () => {
    render(tree({ guards: [CLEAN, DIRTY] }));

    expect(registry?.pending()).toEqual([DIRTY]);
  });

  it('acompanha o estado mais novo da tela', () => {
    const view = render(tree({ guards: [CLEAN] }));

    view.rerender(tree({ guards: [DIRTY] }));
    expect(registry?.pending()).toEqual([DIRTY]);

    view.rerender(tree({ guards: [CLEAN] }));
    expect(registry?.pending()).toEqual([]);
  });

  it('continua valendo para a tela escondida, cujo rascunho segue vivo', () => {
    const view = render(tree({ guards: [DIRTY] }));

    view.rerender(tree({ guards: [DIRTY], hidden: true }));

    expect(registry?.pending()).toEqual([DIRTY]);
  });

  it('depois de `clear()`, a tela que continua montada volta a ser protegida', () => {
    const view = render(tree({ guards: [DIRTY] }));

    registry?.clear();
    view.rerender(tree({ guards: [{ ...DIRTY }] }));

    expect(registry?.pending()).toEqual([DIRTY]);
  });

  it('deixa de valer quando a tela é descartada', () => {
    const view = render(tree({ guards: [DIRTY] }));

    view.rerender(tree({ guards: [] }));

    expect(registry?.pending()).toEqual([]);
  });

  it('limpar esquece o que foi inscrito', () => {
    render(tree({ guards: [DIRTY] }));

    registry?.clear();

    expect(registry?.pending()).toEqual([]);
  });

  it('sem o provedor, não faz nada', () => {
    const { result } = renderHook(() => {
      useSwitchGuard(DIRTY);
      return useSwitchGuards();
    });

    expect(result.current).toBeNull();
  });
});

function leave(): Event {
  const event = new Event('beforeunload', { cancelable: true });
  window.dispatchEvent(event);
  return event;
}

describe('aviso ao fechar ou recarregar', () => {
  it('pede a confirmação do navegador quando há alteração pendente', () => {
    render(tree({ guards: [CLEAN, DIRTY] }));

    expect(leave().defaultPrevented).toBe(true);
  });

  it('não pede quando nada está pendente', () => {
    render(tree({ guards: [CLEAN] }));

    expect(leave().defaultPrevented).toBe(false);
  });

  it('vale para o rascunho da tela escondida', () => {
    const view = render(tree({ guards: [DIRTY] }));

    view.rerender(tree({ guards: [DIRTY], hidden: true }));

    expect(leave().defaultPrevented).toBe(true);
  });

  it('para de pedir quando o provedor sai', () => {
    const view = render(tree({ guards: [DIRTY] }));
    const spy = vi.spyOn(window, 'removeEventListener');

    view.unmount();

    expect(spy).toHaveBeenCalledWith('beforeunload', expect.any(Function));
    spy.mockRestore();
  });
});

describe('diálogos de troca abertos', () => {
  it('sabe se há um aberto até quem o abriu fechar', () => {
    render(tree({ guards: [] }));
    const close = registry?.openDialog();
    const other = registry?.openDialog();

    close?.();
    expect(registry?.hasOpenDialog()).toBe(true);

    other?.();
    expect(registry?.hasOpenDialog()).toBe(false);
  });

  it('limpar esquece também os diálogos', () => {
    render(tree({ guards: [] }));
    registry?.openDialog();

    registry?.clear();

    expect(registry?.hasOpenDialog()).toBe(false);
  });
});
