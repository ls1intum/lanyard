# Lanyard documentation

The Docusaurus site publishes the user, maintainer, and platform admin guides at [docs.lanyard.aet.cit.tum.de](https://docs.lanyard.aet.cit.tum.de). The guides live in `user/`, `maintainer/`, and `admin/`.

Use Node.js 26 and pnpm 12. From this directory:

```sh
pnpm install --frozen-lockfile
pnpm start
pnpm typecheck
pnpm build
```

The public site contains the three guides and their shared landing page. Architecture records and diagrams stay available in the repository.

GitHub Actions builds docs changes on pull requests and deploys them from `main`. The GitHub Pages source must be **GitHub Actions**. The custom domain is `docs.lanyard.aet.cit.tum.de`, with a CNAME record pointing to `ls1intum.github.io`.
