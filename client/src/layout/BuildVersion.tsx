const COMMIT = /^[0-9a-f]{40}$/;

/** The version and commit of this build, with the commit linked on GitHub. */
export function BuildVersion() {
  const commit = __LANYARD_COMMIT__;
  return (
    <span className="build-version">
      Version {__LANYARD_VERSION__}
      {COMMIT.test(commit) && (
        <>
          {' · '}
          <a
            href={`https://github.com/ls1intum/lanyard/commit/${commit}`}
            title={`Commit ${commit}`}
          >
            <code>{commit.slice(0, 7)}</code>
          </a>
        </>
      )}
    </span>
  );
}
