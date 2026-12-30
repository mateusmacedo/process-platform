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
