import type { ReactNode } from 'react';
import { Icon } from '../icons';

export interface TimelineItem { state: 'done' | 'current' | 'todo' | 'stopped'; icon?: string; title: string; text?: ReactNode }
const DEFAULT_ICON = { done: 'check', current: 'hourglass', todo: 'circle', stopped: 'x' } as const;
const STATE_TEXT = { done: 'done', current: 'now', todo: 'not yet', stopped: 'stopped' } as const;

/** Steps of a request in order. The state is also said in words for screen readers. */
export function Timeline({ items, label }: { items: TimelineItem[]; label: string }) {
  return (
    <ol className="timeline" aria-label={label}>
      {items.map((it) => (
        <li key={it.title} className="timeline__item" data-state={it.state} aria-current={it.state === 'current' ? 'step' : undefined}>
          <span className="timeline__dot"><Icon name={it.icon ?? DEFAULT_ICON[it.state]} size="sm" /></span>
          <div>
            <div className="timeline__title">{it.title}<span className="sr-only"> ({STATE_TEXT[it.state]})</span></div>
            {it.text && <div className="small muted">{it.text}</div>}
          </div>
        </li>
      ))}
    </ol>
  );
}
