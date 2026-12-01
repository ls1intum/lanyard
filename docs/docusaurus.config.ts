import type { Config } from '@docusaurus/types';
import type * as Preset from '@docusaurus/preset-classic';

const guides = [
  { id: 'user', label: 'Users' },
  { id: 'maintainer', label: 'Maintainers' },
  { id: 'admin', label: 'Admins' },
];

const config: Config = {
  title: 'Lanyard documentation',
  favicon: 'img/favicon.svg',
  url: 'https://docs.lanyard.aet.cit.tum.de',
  baseUrl: '/',
  trailingSlash: true,
  organizationName: 'ls1intum',
  projectName: 'lanyard',
  onBrokenLinks: 'throw',
  markdown: {
    hooks: { onBrokenMarkdownLinks: 'throw' },
  },
  presets: [
    [
      'classic',
      {
        docs: false,
        blog: false,
        theme: { customCss: './src/css/custom.css' },
      } satisfies Preset.Options,
    ],
  ],
  plugins: guides.map(({ id }) => [
    '@docusaurus/plugin-content-docs',
    {
      id,
      path: id,
      routeBasePath: id,
      sidebarPath: './sidebars.ts',
    },
  ]),
  themes: [
    [
      '@easyops-cn/docusaurus-search-local',
      {
        hashed: true,
        indexBlog: false,
        indexPages: false,
        docsPluginIdForPreferredVersion: 'user',
        docsDir: guides.map(({ id }) => id),
        docsRouteBasePath: guides.map(({ id }) => id),
      },
    ],
  ],
  themeConfig: {
    colorMode: { respectPrefersColorScheme: true },
    navbar: {
      title: 'Lanyard Docs',
      logo: { alt: '', src: 'img/lanyard.svg' },
      items: guides.map(({ id, label }) => ({
        to: `/${id}/`,
        label,
        position: 'left',
      })),
    },
    footer: {
      style: 'dark',
      links: [
        {
          title: 'Guides',
          items: guides.map(({ id, label }) => ({ to: `/${id}/`, label })),
        },
        {
          title: 'Lanyard',
          items: [{ href: 'https://aet.cit.tum.de/', label: 'AET at TUM' }],
        },
      ],
    },
  } satisfies Preset.ThemeConfig,
};

export default config;
