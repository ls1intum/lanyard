import { PageFrame } from './shell';
import type { PageDef } from './pages';

export function App({ page }: { page: PageDef }) {
  const { Component, ...frame } = page;
  return (
    <PageFrame frame={frame}>
      <Component />
    </PageFrame>
  );
}
