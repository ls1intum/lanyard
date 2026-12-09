import { useEffect } from 'react';
import { Loading } from '../common';

/** The callback URL again, marked so that the application server finishes the GitHub link instead of sending this page. */
export function resumeUrl(href: string) {
  const url = new URL(href);
  url.searchParams.set('resume', 'true');
  return url.href;
}

function replaceLocation(url: string) {
  window.location.replace(url);
}

/**
 * The interim page of the GitHub link callback. GitHub's redirect is cross-site, so the browser leaves out the
 * `SameSite=Strict` session cookies and the application server sends the web client instead of linking. Reloading
 * from this Lanyard page makes the navigation same-site, so the cookies are sent and the server finishes the link.
 *
 * The route sits outside the app shell and must make no API calls: without the access cookie `/api/me` answers 401,
 * the refresh that follows fails as well, and the server then clears the session cookies in the middle of linking.
 */
export function GitHubCallbackPage({ go = replaceLocation }: { go?: (url: string) => void }) {
  useEffect(() => {
    go(resumeUrl(window.location.href));
  }, [go]);
  return (
    <main className="container">
      <Loading />
    </main>
  );
}

export default GitHubCallbackPage;
