# Documents for Outline

This folder holds the planning documents that left the repository (issue [#28](https://github.com/ls1intum/lanyard/issues/28)), ready for a manual import into Outline. Delete the folder once the import is done.

## Import

1. Zip the `Lanyard` folder: `cd outline && zip -r lanyard-outline.zip Lanyard`.
2. In Outline, open **Settings → Import**, choose **Markdown (zip)**, and upload the zip. Outline creates one document per Markdown file and uploads the screenshots that `mockups.md` references.
3. Check that the diagrams on the design page, the screenshots on the mockups page and the links between the pages work.
4. Put the collection's address into `AGENTS.md` and `docs/adr/0001-decisions-before-the-first-commit.md`, which name the collection without a link today.
5. Delete this folder in a pull request.

## Contents

| Document | Was | Language |
|---|---|---|
| `Lanyard/requirements.md` | `REQUIREMENTS.md` | English |
| `Lanyard/design.md` and `Lanyard/diagrams/` | `DESIGN.md` and the SVG exports of `docs/diagrams/` | English |
| `Lanyard/github-app-design.md` | `GITHUB_APP.md` (the operating instructions are now in `docs/admin/github-app.md`) | English |
| `Lanyard/project-layout.md` | `PROJECT_LAYOUT.md` | English |
| `Lanyard/mvp.md` | `MVP.md` | German |
| `Lanyard/timeline.md` | `TIMELINE.md` | English |
| `Lanyard/itg-alignment.md` | `ITG_ABSTIMMUNG.md` | German |
| `Lanyard/team-update-2026-11-17.md` | `wiki/context/presentation-2026-11-17/team-update.md` | English |
| `Lanyard/mockups.md` and `Lanyard/mockups/screenshots/` | `wiki/context/mockups/README.md` and its screenshots | English |

The documents link to each other with relative links, which the import turns into Outline links. The Apollon sources of the diagrams stay in the repository under `docs/diagrams/`.

Links to documents that stay in the repository point to `https://github.com/ls1intum/lanyard/blob/main/…`.
