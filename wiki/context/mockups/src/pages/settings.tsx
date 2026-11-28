import { useState } from 'react';
import { Button, Card, Checkbox, Dialog, Message, Tab, TabList, TabPanel, TabPanels, Tabs, Tag, ToggleSwitch } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';

export const meta: PageMeta = { title: 'Account settings', role: 'student', description: 'Linked accounts, emails and your data.' };

const MAILS = [
  { id: 'mail-decision', title: 'Decisions on your requests', text: 'A maintainer approved or rejected a request, or an extension. A rejection includes the comment of the maintainer.', on: true },
  { id: 'mail-reminder', title: 'Your access ends soon', text: 'Reminders before an access ends, so you can ask for an extension in time. The admins set how many and when, for example 30 and 7 days before.', on: true },
  { id: 'mail-invite', title: 'GitHub invitation', text: 'The invitation to the organization is waiting for you, and when it is about to expire.', on: true },
];
/** Emails only maintainers and org admins get (REQ-6, REQ-10, MEM-4). */
const MAINT_MAILS = [
  { id: 'mail-requests', title: 'New requests and extension requests', text: 'Someone asked for developer access or for an extension in a project you maintain.', on: true },
  { id: 'mail-digest', title: 'Weekly list of developers whose access ends soon', text: 'Once a week, the developers of your projects whose access ends within the reminder time, for example the next 30 days. You can remind them or extend their access.', on: true },
  { id: 'mail-appointment', title: 'Your appointment ends soon', text: 'Reminders before your own appointment as maintainer ends. Organization admins also get them for the maintainers they can renew.', on: true },
];
type Mail = (typeof MAILS)[number];

export default function Settings() {
  const [mail, setMail] = useState<Record<string, boolean>>(Object.fromEntries([...MAILS, ...MAINT_MAILS].map((m) => [m.id, m.on])));
  const [asMaintainer, setAsMaintainer] = useState(false);
  const [saved, setSaved] = useState(false);
  const [askOpen, setAskOpen] = useState(false);
  const [understood, setUnderstood] = useState(false);
  const [asked, setAsked] = useState(false);
  const close = () => { setAskOpen(false); setUnderstood(false); };
  const mailList = (list: Mail[], label: string) => (
    <Card>
      <ul className="settings__mails" role="list" aria-label={label}>
        {list.map((m) => (
          <li key={m.id}>
            <div className="grow">
              <label htmlFor={m.id} className="settings__mail-title">{m.title}</label>
              <p id={`${m.id}-d`} className="small muted">{m.text}</p>
            </div>
            <ToggleSwitch id={m.id} aria-describedby={`${m.id}-d`} checked={mail[m.id]} onChange={(v) => { setMail({ ...mail, [m.id]: v }); setSaved(false); }} />
          </li>
        ))}
      </ul>
    </Card>
  );

  return (
    <div className="container container--narrow page settings">
      <div className="page-head">
        <h1>Account settings</h1>
        <p>Mia Hartmann, TUM ID ga47xyz, mia.hartmann@tum.de. Name, TUM ID and email come from your TUM account.</p>
      </div>

      <Tabs defaultValue="accounts">
        <TabList aria-label="Settings">
          <Tab value="accounts">Linked accounts</Tab>
          <Tab value="emails">Emails</Tab>
          <Tab value="data">Your data</Tab>
        </TabList>
        <TabPanels>
          <TabPanel value="accounts">
            <div className="stack-lg settings__panel">
              <section aria-labelledby="acc-h">
                <h2 id="acc-h">Linked accounts</h2>
                <p className="section__hint">Lanyard uses these accounts to give you access. Maintainers see your GitHub picture when they review a request.</p>
                <div className="stack">
                  <Card>
                    <div className="settings__account">
                      <span className="settings__logo" aria-hidden="true"><Icon name="brand-github" size="lg" /></span>
                      <div className="grow">
                        <h3>GitHub</h3>
                        <p><strong>@mia-hartmann</strong>, linked on 14 October 2026</p>
                        <p className="small muted">Picture confirmed on 14 October 2026. You change the picture on GitHub, not here.</p>
                      </div>
                      <Tag severity="success"><Icon name="lock" size="sm" />Permanent link</Tag>
                    </div>
                    <p className="small muted settings__rule">One GitHub account per TUM account. The link cannot be changed or removed, not by you and not by an admin. To use another GitHub account, your whole user has to be deleted (see "Your data").</p>
                  </Card>
                  <Card>
                    <div className="settings__account">
                      <span className="settings__logo" aria-hidden="true"><Icon name="brand-slack" size="lg" /></span>
                      <div className="grow">
                        <h3>Slack</h3>
                        <p>Optional. Maintainers would also see your Slack picture, and approval would add you to the project channel.</p>
                        <p className="small muted">Not available yet. This comes in a later version.</p>
                      </div>
                      <Tag severity="secondary">Coming later</Tag>
                    </div>
                    <div className="settings__rule"><Button severity="secondary" variant="outlined" disabled icon={<Icon name="brand-slack" />}>Link Slack account</Button></div>
                  </Card>
                </div>
              </section>
            </div>
          </TabPanel>

          <TabPanel value="emails">
            <section className="settings__panel" aria-labelledby="mail-h">
              <h2 id="mail-h">Emails</h2>
              <p className="section__hint">Lanyard sends these emails to mia.hartmann@tum.de. Choose what you want to receive.</p>
              {mailList(MAILS, 'Emails about your access')}
              {asMaintainer && (
                <div className="settings__maint">
                  <h3 id="mail-maint-h">As maintainer of Hyperion</h3>
                  <p className="small muted">Shown to maintainers and organization admins only.</p>
                  {mailList(MAINT_MAILS, 'Emails as maintainer')}
                </div>
              )}
              <Message severity="info" icon={<Icon name="info-circle" />} role="note" className="settings__note">
                Error emails cannot be switched off. They go to maintainers and admins when a removal or a sync with GitHub fails, so you will only see them if you get one of these roles. Maintainers and admins also choose here which emails they get about requests, members whose access ends soon and their appointment.
              </Message>
              <div className="cluster settings__save">
                <Button icon={<Icon name="check" />} onClick={() => setSaved(true)}>Save email settings</Button>
              </div>
              <div role="status" className="settings__status">{saved && <Message severity="success" icon={<Icon name="circle-check" />}>Your email settings are saved.</Message>}</div>
              <div className="settings__preview">
                <ToggleSwitch id="preview-maint" checked={asMaintainer} onChange={setAsMaintainer} />
                <label htmlFor="preview-maint" className="small">Mockup only: show the emails a maintainer also gets</label>
              </div>
            </section>
          </TabPanel>

          <TabPanel value="data">
            <div className="stack-lg settings__panel">
              <section aria-labelledby="idle-h">
                <h2 id="idle-h">Inactive accounts</h2>
                <Message severity="info" icon={<Icon name="clock" />} role="note">
                  Lanyard deletes your account and the link to your GitHub account after <strong>2 years without a sign-in</strong>, once you have no pending or active access and your request details are gone. Your last sign-in was today, 21 October 2026. Every sign-in starts the two years again.
                </Message>
              </section>

              <section aria-labelledby="keep-h">
                <h2 id="keep-h">What Lanyard keeps about you</h2>
                <ul className="settings__keep">
                  <li>Name, TUM ID, email address and your GitHub account.</li>
                  <li>That and when you accepted the code of conduct. Lanyard stores no pictures.</li>
                  <li>Request details: deleted one year after your last access ends.</li>
                  <li>The audit log of actions: kept for one year.</li>
                </ul>
              </section>

              <section aria-labelledby="del-h">
                <h2 id="del-h">Delete my data</h2>
                <p className="section__hint">Only platform admins can delete a user. You can ask them to do it.</p>
                {asked ? (
                  <Message severity="success" icon={<Icon name="circle-check" />}>Your request is sent to the platform admins. They contact you at mia.hartmann@tum.de.</Message>
                ) : (
                  <Card>
                    <div className="stack">
                      <p>When your user is deleted, <strong>all your access ends immediately</strong>, including your 3 active projects (Hyperion, Iris, Helios), and your user record and GitHub link are removed. You can sign in again later and link a GitHub account again, but you have to request access again.</p>
                      <div><Button severity="danger" variant="outlined" icon={<Icon name="trash" />} onClick={() => setAskOpen(true)}>Ask to delete my data</Button></div>
                    </div>
                  </Card>
                )}
              </section>
            </div>
          </TabPanel>
        </TabPanels>
      </Tabs>

      <Dialog
        open={askOpen}
        onOpenChange={(o) => { if (!o) close(); }}
        header="Ask to delete your data?"
        size="small"
        footer={
          <>
            <Button severity="secondary" variant="outlined" onClick={close}>Cancel</Button>
            <Button severity="danger" disabled={!understood} onClick={() => { close(); setAsked(true); }}>Send request</Button>
          </>
        }
      >
        <div className="stack">
          <p>The platform admins delete your user. Your access to Hyperion, Iris and Helios ends at once and Lanyard removes you from the GitHub teams. This cannot be undone.</p>
          <label className="settings__confirm">
            <Checkbox checked={understood} onChange={setUnderstood} />
            <span>I understand that all my access ends immediately.</span>
          </label>
        </div>
      </Dialog>
    </div>
  );
}
