import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { createRoot } from 'react-dom/client';
import { createBrowserRouter, RouterProvider } from 'react-router';
import './styles/layers.css';
import '@tumaet/ui-react/styles.css';
import './styles/tokens.css';
import './styles/app.css';
import { configureLanyardApi } from './api/fetcher';
import { appRoutes } from './routes';

configureLanyardApi();

const router = createBrowserRouter(appRoutes);

const cache = new QueryClient({
  defaultOptions: { queries: { retry: false, staleTime: 10_000, refetchOnWindowFocus: true } },
});

const element = document.getElementById('root');
if (!element) throw new Error('Lanyard needs a root element.');
createRoot(element).render(
  <QueryClientProvider client={cache}>
    <RouterProvider router={router} />
  </QueryClientProvider>,
);
