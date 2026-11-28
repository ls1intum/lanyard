import { useState } from 'react';
import { Button, Message, Tab, TabList, TabPanel, TabPanels, Table, Tabs, Tag } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { ORGS, type Owner } from '../components/platform-data';
import { PlatformPerson } from '../components/platform-parts';

export const meta: PageMeta = {
  title: 'Organization admins', role: 'platform', current: 'manage', side: 'platform', sideActive: 'org-admins',
  description: 'The owners of each GitHub organization, read from GitHub. They are the organization admins in Lanyard.',
};

/** GitHub recommends at least two owners per organization. */
const MIN_OWNERS = 2;

function OwnerRow({ o }: { o: Owner }) {
  return (
    <tr>
      <th scope="row"><PlatformPerson name={`@${o.gh}`} sub="Owner on GitHub" mark={o.gh.slice(0, 2).toUpperCase()} /></th>
      <td>
        {o.name
          ? <>{o.name}<div className="small muted">TUM ID {o.tum}</div></>
          : <Tag severity="warn"><Icon name="alert-triangle" size="sm" /> No Lanyard account</Tag>}
      </td>
      <td>
        {o.name
          ? <>Organization admin<div className="small muted">Maintainer of every project, appoints maintainers</div></>
          : <span className="small muted">Nothing in Lanyard until this person signs in with TUM and links the GitHub account @{o.gh}</span>}
      </td>
    </tr>
  );
}

export default function OrgAdmins() {
  const [status, setStatus] = useState('');
  return (
    <div className="container page">
      <div className="page-head">
        <h1>Organization admins</h1>
        <p>
          The organization admins are the owners of each GitHub organization. Lanyard reads them from GitHub when it checks the installation,
          every night and when GitHub reports a change, and matches them to people by their linked GitHub account. In Lanyard they are maintainers
          of every project in their organization and appoint its maintainers. They have no end date and are in no project team, because an owner
          already has full access on GitHub.
        </p>
      </div>

      <div className="stack">
        <Message severity="info" icon={<Icon name="lock" />}>
          Lanyard never adds, changes or removes an owner. To change the organization admins, change the owners of the organization on GitHub.
        </Message>
        <div role="status" aria-live="polite">{status && <Message severity="success" icon={<Icon name="circle-check" />} dismissible onDismiss={() => setStatus('')}>{status}</Message>}</div>

        <Tabs defaultValue="ls1intum">
          <TabList aria-label="Organizations">
            {ORGS.map((o) => <Tab key={o.login} value={o.login}>{o.login} ({o.owners.length})</Tab>)}
          </TabList>
          <TabPanels>
            {ORGS.map((o) => (
              <TabPanel key={o.login} value={o.login}>
                <div className="orgadmins-panel">
                  <div className="cluster cluster--between">
                    <h2>Owners of {o.login}</h2>
                    {o.status === 'active' && (
                      <div className="cluster">
                        <a href={`https://github.com/orgs/${o.login}/people`} target="_blank" rel="noreferrer">Owners on GitHub <Icon name="external-link" size="sm" /></a>
                        <Button severity="secondary" variant="outlined" icon={<Icon name="refresh" />} onClick={() => setStatus(`Lanyard read the owners of ${o.login} again. Nothing changed.`)}>Read owners now</Button>
                      </div>
                    )}
                  </div>
                  {o.status === 'inactive' ? (
                    <Message severity="info" icon={<Icon name="info-circle" />}>
                      The GitHub App is not installed in {o.login} yet. Lanyard reads the owners once the installation is verified. <a href="add-org.html?step=2">Open the installation steps</a>.
                    </Message>
                  ) : (
                    <>
                      {o.owners.length < MIN_OWNERS && (
                        <Message severity="warn" icon={<Icon name="alert-triangle" />}>{o.login} has only one owner. GitHub recommends at least two.</Message>
                      )}
                      {o.owners.some((x) => !x.name) && (
                        <Message severity="warn" icon={<Icon name="alert-triangle" />}>
                          {o.owners.filter((x) => !x.name).map((x) => `@${x.gh}`).join(', ')} {o.owners.filter((x) => !x.name).length === 1 ? 'is an owner' : 'are owners'} on GitHub without a Lanyard account. Lanyard reports this in the access checks.
                        </Message>
                      )}
                      <div className="platform-tablewrap">
                        <Table>
                          <caption className="sr-only">Owners of {o.login}</caption>
                          <thead><tr><th scope="col">Owner on GitHub</th><th scope="col">Lanyard user</th><th scope="col">In Lanyard</th></tr></thead>
                          <tbody>{o.owners.map((x) => <OwnerRow key={x.gh} o={x} />)}</tbody>
                        </Table>
                      </div>
                      <p className="small muted">Read from GitHub on {o.checked}.</p>
                    </>
                  )}
                </div>
              </TabPanel>
            ))}
          </TabPanels>
        </Tabs>
        <p className="small muted">Every change of the owners that Lanyard reads is written to the <a href="audit-platform.html">audit log</a>. Maintainers are appointed per project by platform admins and organization admins.</p>
      </div>
    </div>
  );
}
