import { useState, type ReactNode } from 'react';
import { Checkbox, Message, Panel } from '@tumaet/ui-react';
import { Icon } from '../icons';

/** Where the AET code of conduct is fetched from (COC-2, configuration value conductSourceUrl). Placeholder until the owner provides the AET page. The text below is the last stored copy. */
export const CONDUCT_SOURCE = 'https://github.com/ls1intum/.github/blob/main/profile/README.md';
export const CONDUCT_FETCHED = '21 October 2026, 08:10';

/** The text as published in the source, shown as is: headings and paragraphs are not edited. */
export function ConductText() {
  return (
    <div className="conduct-text">
      <h4>Contribution guidelines</h4>
      <p>We encourage you to dive in and contribute to our projects. Here is how you can get started:</p>
      <ol>
        <li><strong>Explore our repositories</strong>: Check out the repositories available under our organization. Each repository includes detailed documentation to help you understand its purpose and how to contribute.</li>
        <li><strong>Follow our coding standards</strong>: We adhere to specific coding standards and practices to maintain consistency and quality across our projects. Please review the contribution guidelines within each repository before submitting your work.</li>
        <li><strong>Join discussions</strong>: Engage with the team in issue tracking, pull requests, and discussions. Your insights and feedback are invaluable.</li>
      </ol>
      <h4>Identity and transparency</h4>
      <p>To ensure a transparent and trustworthy environment, we have established different guidelines for members of our organization and external contributors.</p>
      <h5>For members of our organization</h5>
      <ol>
        <li><strong>Real names required</strong>: As a member of our organization, you must use your full real name in your GitHub profile. This is a prerequisite for joining our organization. Using a real name is crucial for building trust within the team and the broader community. It fosters accountability and transparency, which are essential for collaborative work.</li>
        <li><strong>Profile picture</strong>: Members are required to upload an authentic profile picture. Use a clear, professional image and avoid comic-like pictures, memojis, or other non-authentic picture styles. It helps others easily identify and connect with you, which is crucial for effective collaboration.</li>
        <li><strong>Direct branching and PR creation</strong>: As a member, you are encouraged to create branches and pull requests (PRs) directly within the repository. Please follow the internal branching and code review processes outlined in the respective repository.</li>
      </ol>
      <h5>For external contributors</h5>
      <ol>
        <li><strong>Identity verification</strong>: External contributions will only be considered if the contributor uses their real name and an authentic profile picture (see above).</li>
        <li><strong>Forking the repository</strong>: External contributors fork the repository and work on changes in their own branches.</li>
        <li><strong>Submit a pull request</strong>: Once your work is complete, submit a pull request for review. Ensure that your branch is up to date with the main branch before submitting.</li>
        <li><strong>Compliance</strong>: Contributions from external contributors that do not adhere to these guidelines may not be accepted.</li>
      </ol>
      <h4>References and best practices</h4>
      <ul>
        <li>We align our guidelines with the GitHub Acceptable Use Policies, which stress the importance of authenticity and transparency in user profiles.</li>
        <li>For more insights on contributing to open-source projects, we recommend reviewing the Open Source Guides by GitHub.</li>
      </ul>
      <p>By following these guidelines, we foster a collaborative environment built on mutual trust and respect, essential for the success of our project.</p>
    </div>
  );
}

/** The AET guidelines: one set for all projects, from a page set in the platform configuration (ORG-5). Sample text. */
export function GuidelinesText() {
  return (
    <div className="conduct-text">
      <h4>Working in AET projects</h4>
      <p>Work in branches and open pull requests. Another person reviews your changes before they are merged. The main branch is protected.</p>
      <h4>Repository access</h4>
      <p>Your access is tied to one project and ends on its end date. Do not copy code out of the organization and do not share your access with others.</p>
      <h4>Secrets and data</h4>
      <p>Never commit keys, tokens or personal data. If you find a secret in the history, tell a maintainer at once.</p>
    </div>
  );
}

/** Checkbox with its label and an error text that is announced and linked to the box. */
function CheckRow({ id, checked, onChange, error, children }: { id: string; checked: boolean; onChange: (c: boolean) => void; error?: string; children: ReactNode }) {
  return (
    <div>
      <div className="rules__row">
        <Checkbox id={id} checked={checked} invalid={!!error} aria-describedby={error ? `${id}-err` : undefined} onChange={onChange} />
        <label className="rules__label" htmlFor={id}>{children}</label>
      </div>
      {error && <p className="period__error" id={`${id}-err`} role="alert"><Icon name="alert-triangle" size="sm" /> {error}</p>}
    </div>
  );
}

function Source({ fetched }: { fetched?: boolean }) {
  return (
    <p className="small muted">
      {fetched ? 'Shown as published, last fetched ' + CONDUCT_FETCHED + '. ' : null}
      <a href={CONDUCT_SOURCE} target="_blank" rel="noreferrer">Open the original <Icon name="external-link" size="sm" /></a>
    </p>
  );
}

export interface RulesState { conduct: boolean; guidelines: boolean }
export const NO_RULES: RulesState = { conduct: false, guidelines: false };

/** Step "Rules" of the request: both texts and one checkbox for each (COC-1, COC-3). */
export function RulesStep({ org, value, onChange, showErrors }: { org: string; value: RulesState; onChange: (v: RulesState) => void; showErrors?: boolean }) {
  return (
    <div className="stack-lg">
      <div className="stack">
        <h3 id="conduct-h">AET code of conduct</h3>
        <Source fetched />
        <div className="conduct-scroll" tabIndex={0} role="region" aria-labelledby="conduct-h"><ConductText /></div>
        <CheckRow id="rules-conduct" checked={value.conduct} onChange={(c) => onChange({ ...value, conduct: c })} error={showErrors && !value.conduct ? 'Accept the AET code of conduct to continue.' : undefined}>I have read and accept the AET code of conduct.</CheckRow>
      </div>
      <div className="stack">
        <h3 id="guidelines-h">AET guidelines</h3>
        <div className="conduct-scroll conduct-scroll--short" tabIndex={0} role="region" aria-labelledby="guidelines-h"><GuidelinesText /></div>
        <CheckRow id="rules-guidelines" checked={value.guidelines} onChange={(c) => onChange({ ...value, guidelines: c })} error={showErrors && !value.guidelines ? 'Accept the AET guidelines to continue.' : undefined}>I have read and accept the AET guidelines. They are the same for every project.</CheckRow>
      </div>
      {org !== 'ls1intum' && (
        <Message severity="info" icon={<Icon name="info-circle" />}>
          The AET code of conduct and the AET guidelines apply to every organization, also to {org}.
        </Message>
      )}
    </div>
  );
}

/** One checkbox with the texts behind a toggle, for the extension dialog (COC-1). */
export function RulesCheck({ org, checked, onChange, invalid, children }: { org: string; checked: boolean; onChange: (c: boolean) => void; invalid?: boolean; children?: ReactNode }) {
  const [collapsed, setCollapsed] = useState(true);
  return (
    <div className="stack">
      <Panel header="Read the AET code of conduct and the guidelines" toggleable collapsed={collapsed} onCollapsedChange={setCollapsed}>
        <div className="stack">
          <Source fetched />
          <div className="conduct-scroll conduct-scroll--short" tabIndex={0} role="region" aria-label="AET code of conduct"><ConductText /></div>
          <div className="conduct-scroll conduct-scroll--short" tabIndex={0} role="region" aria-label="AET guidelines"><GuidelinesText /></div>
        </div>
      </Panel>
      <CheckRow id={`rules-check-${org}`} checked={checked} onChange={onChange} error={invalid ? 'Accept the rules to send your request.' : undefined}>I accept the AET code of conduct and the AET guidelines again.</CheckRow>
      {children}
    </div>
  );
}
