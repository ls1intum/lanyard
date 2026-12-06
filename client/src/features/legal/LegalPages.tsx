import { Page } from '../common';

// Issue #25: the legal text still needs the responsible TUM contact's review. Until then both pages say so.

/** The legal notice (Impressum), reachable without signing in. */
export function LegalNoticePage() {
  return (
    <Page title="Legal notice" narrow>
      <p>TBD</p>
    </Page>
  );
}

/** The privacy policy (Datenschutzerklärung), reachable without signing in. */
export function PrivacyPolicyPage() {
  return (
    <Page title="Privacy policy" narrow>
      <p>TBD</p>
    </Page>
  );
}
