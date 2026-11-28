import { renderToString } from 'react-dom/server';
import { App } from './app';
import { PAGES } from './pages.gen';

export const pages = PAGES.map((p) => ({ file: p.file, title: p.title, description: p.description ?? p.title }));
export const render = (file: string) => renderToString(<App page={PAGES.find((p) => p.file === file)!} />);
