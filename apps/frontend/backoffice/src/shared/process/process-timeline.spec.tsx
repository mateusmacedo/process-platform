import { fireEvent, render, screen } from '@testing-library/react';

import { fakeTimelineEntry } from '@/shared/api/run-api-fake';

import { ProcessTimeline } from './process-timeline';

const ENTRIES = [
  fakeTimelineEntry({ eventId: 'e1', body: { trigger: 'column' } }),
];

describe('ProcessTimeline', () => {
  it('não mostra nada sem fatos', () => {
    const { container } = render(
      <ProcessTimeline entries={[]} hasMore={false} onLoadMore={vi.fn()} />,
    );

    expect(container.textContent).toBe('');
  });

  it('pede a página seguinte pelo botão de registros mais antigos', () => {
    const onLoadMore = vi.fn();
    render(
      <ProcessTimeline entries={ENTRIES} hasMore onLoadMore={onLoadMore} />,
    );

    fireEvent.click(
      screen.getByRole('button', { name: 'Ver registros mais antigos' }),
    );

    expect(onLoadMore).toHaveBeenCalledTimes(1);
  });

  it('mostra o erro, mantém os fatos lidos e oferece tentar de novo', () => {
    const onLoadMore = vi.fn();
    render(
      <ProcessTimeline
        entries={ENTRIES}
        hasMore
        onLoadMore={onLoadMore}
        error="O servidor encontrou um problema."
      />,
    );

    expect(screen.getByRole('alert').textContent).toBe(
      'O servidor encontrou um problema.',
    );
    expect(screen.getAllByRole('listitem')).toHaveLength(1);
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    expect(onLoadMore).toHaveBeenCalledTimes(1);
  });

  it('desabilita o botão enquanto lê a página seguinte', () => {
    render(
      <ProcessTimeline
        entries={ENTRIES}
        hasMore
        onLoadMore={vi.fn()}
        loadingMore
      />,
    );

    const button = screen.getByRole('button', { name: 'Carregando…' });
    expect((button as HTMLButtonElement).disabled).toBe(true);
  });

  it('não oferece a página seguinte quando não há mais fatos', () => {
    render(
      <ProcessTimeline
        entries={ENTRIES}
        hasMore={false}
        onLoadMore={vi.fn()}
      />,
    );

    expect(screen.queryByRole('button')).toBeNull();
  });
});
