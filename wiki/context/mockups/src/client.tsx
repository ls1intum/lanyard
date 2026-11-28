import { hydrateRoot } from 'react-dom/client';
import { App } from './app';
import { PAGES } from './pages.gen';

const page = PAGES.find((p) => p.file === document.body.dataset.page);
const root = document.getElementById('root');
if (page && root) hydrateRoot(root, <App page={page} />);
