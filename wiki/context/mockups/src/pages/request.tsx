import { useEffect, useRef, useState } from 'react';
import { Button, Card, FormField, Message, Select, Textarea, buttonAttributes } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { GITHUB, PROJECTS, projectById } from '../components/access-data';
import { TODAY, fmt } from '../components/dates';
import { EMPTY_PERIOD, PeriodPicker, periodEnd, periodError, type PeriodState } from '../components/period-picker';
import { NO_RULES, RulesStep, type RulesState } from '../components/conduct';

export const meta: PageMeta = {
  title: 'Request access',
  role: 'student',
  current: 'projects',
  description: 'Request access to a project in three steps: project and period, rules, review.',
};

const STEPS = ['Project and period', 'Rules', 'Review'];

/** Why a project cannot be requested right now (REQ-8: withdraw first; extensions are made on Your access). */
function blocked(id: string): string | null {
  const p = projectById(id);
  if (p?.state === 'active') return `You already have access to ${p.name}. To stay longer, ask for an extension on the page Your access.`;
  if (p?.state === 'in-review') return `Your request for ${p.name} is still in review. Withdraw it on the page Your access before you send a new one.`;
  return null;
}
const optionLabel = (id: string) => {
  const p = projectById(id)!;
  return `${p.name} (${p.org})${p.state === 'active' ? ', you have access' : p.state === 'in-review' ? ', request in review' : ''}`;
};

export default function Request() {
  const [step, setStep] = useState(1);
  const [project, setProject] = useState('hephaestus');
  const [period, setPeriod] = useState<PeriodState>(EMPTY_PERIOD);
  const [why, setWhy] = useState('');
  const [rules, setRules] = useState<RulesState>(NO_RULES);
  const [tried, setTried] = useState(false);
  const [sent, setSent] = useState(false);
  const heading = useRef<HTMLHeadingElement>(null);
  const first = useRef(true);

  useEffect(() => {
    const q = new URLSearchParams(location.search).get('project');
    if (q && projectById(q)) setProject(q);
  }, []);
  useEffect(() => {
    if (first.current) { first.current = false; return; }
    heading.current?.focus();
  }, [step, sent]);

  const p = projectById(project)!;
  const projectError = blocked(project);
  const pErr = periodError(period, 'new');
  const end = periodEnd(period, 'new');
  const step1Ok = !projectError && !pErr;
  const step2Ok = rules.conduct && rules.guidelines;

  const next = () => {
    const ok = step === 1 ? step1Ok : step === 2 ? step2Ok : true;
    if (!ok) { setTried(true); return; }
    setTried(false);
    setStep(step + 1);
  };
  const back = () => { setTried(false); setStep(step - 1); };

  if (sent) {
    return (
      <div className="container container--narrow page">
        <Card>
          <div className="request-panel" role="status">
            <Message severity="success" icon={<Icon name="circle-check" />}>Your request for {p.name} is sent.</Message>
            <h1 tabIndex={-1} ref={heading}>Request sent</h1>
            <p>The maintainers of {p.name} ({p.maintainers.join(', ')}) review your request and your GitHub picture. We tell you on the page Your access when they decide.</p>
            <div className="cluster">
              <a href="request-status.html" {...buttonAttributes()}>See the status</a>
              <a href="home.html" {...buttonAttributes({ variant: 'text' })}>Back to your access</a>
            </div>
          </div>
        </Card>
      </div>
    );
  }

  const errors: string[] = [];
  if (tried && step === 1) {
    if (projectError) errors.push('Choose a project you can request.');
    if (pErr) errors.push(pErr.text);
  }
  if (tried && step === 2 && !step2Ok) errors.push('Accept the AET code of conduct and the AET guidelines to continue.');

  return (
    <div className="container container--narrow page">
      <ol className="breadcrumb" aria-label="Breadcrumb">
        <li><a href="projects-signed-in.html">Projects</a></li>
        <li aria-current="page">Request access</li>
      </ol>
      <div className="page-head">
        <h1>Request access to a project</h1>
        <p>A maintainer of the project decides on your request. Your access always has an end date.</p>
      </div>

      <ol className="request-steps" aria-label="Steps">
        {STEPS.map((s, i) => (
          <li key={s} className="request-steps__item" aria-current={step === i + 1 ? 'step' : undefined} data-done={step > i + 1 || undefined}>
            <span className="request-steps__num">{step > i + 1 ? <Icon name="check" size="sm" /> : i + 1}</span>
            <span className="request-steps__label"><span className="sr-only">Step {i + 1}: </span>{s}{step > i + 1 && <span className="sr-only"> (done)</span>}</span>
          </li>
        ))}
      </ol>

      <Card>
        <div className="request-panel">
          <h2 tabIndex={-1} ref={heading}>{step === 1 ? 'Choose project and period' : step === 2 ? 'Read and accept the rules' : 'Review and send your request'}</h2>
          {errors.length > 0 && (
            <Message severity="error" icon={<Icon name="alert-triangle" />}>
              {errors.length === 1 ? errors[0] : <>Fix these points to continue: <ul className="request-errors">{errors.map((e) => <li key={e}>{e}</li>)}</ul></>}
            </Message>
          )}

          {step === 1 && (
            <>
              <FormField controlId="request-project" label="Project" required invalid={tried && !!projectError} error={projectError} hint="Only projects that take requests are listed.">
                <Select
                  id="request-project"
                  aria-invalid={tried && !!projectError}
                  options={PROJECTS.map((x) => ({ value: x.id, label: optionLabel(x.id) }))}
                  optionLabel="label"
                  optionValue="value"
                  value={project}
                  onChange={(v) => v && setProject(String(v))}
                />
              </FormField>
              <p className="small muted request-project-hint">
                Organization {p.org}, {p.repos} repositories. Maintainers: {p.maintainers.join(', ')}. Access to the repositories comes through the GitHub team of the project.
              </p>
              <PeriodPicker mode="new" value={period} onChange={setPeriod} showErrors={tried || period.custom !== null} />
              <FormField label="Why do you need access? (optional)" hint="For example: your thesis or course. The maintainers read it when they review. Up to 500 characters.">
                <Textarea rows={3} maxLength={500} value={why} onChange={(e) => setWhy(e.target.value)} />
              </FormField>
            </>
          )}

          {step === 2 && <RulesStep org={p.org} value={rules} onChange={setRules} showErrors={tried} />}

          {step === 3 && (
            <>
              <dl className="facts">
                <dt>Project</dt>
                <dd>{p.name} ({p.org})<Button className="facts__edit" size="small" variant="text" onClick={() => setStep(1)}>Change<span className="sr-only"> project</span></Button></dd>
                <dt>GitHub account</dt>
                <dd>{GITHUB}</dd>
                <dt>Access until</dt>
                <dd>
                  {end ? fmt(end) : ''}{' '}
                  <span className="muted">{period.choice === 'custom' ? '(your chosen date)' : '(counted from the day you join the team; shown for today)'}</span>
                  <Button className="facts__edit" size="small" variant="text" onClick={() => setStep(1)}>Change<span className="sr-only"> period</span></Button>
                </dd>
                <dt>Your reason</dt>
                <dd>{why.trim() ? why : <span className="muted">Not given</span>}</dd>
                <dt>Rules</dt>
                <dd>AET code of conduct and AET guidelines, accepted {fmt(TODAY)}<Button className="facts__edit" size="small" variant="text" onClick={() => setStep(2)}>Read again</Button></dd>
                <dt>Picture</dt>
                <dd>The maintainers see your GitHub picture. Lanyard stores no pictures.</dd>
              </dl>
              <div>
                <h3>What happens next</h3>
                <ol className="request-next">
                  <li>A maintainer of {p.name} reviews your request and your GitHub picture.</li>
                  <li>If they approve, GitHub invites you to the organization {p.org}. Accept the invitation.</li>
                  <li>You are added to the project team. Your access ends on the date shown above and is removed then.</li>
                </ol>
              </div>
            </>
          )}

          <div className="request-actions">
            {step === 1 ? <a href="projects-signed-in.html" {...buttonAttributes({ variant: 'text' })}>Cancel</a> : <Button severity="secondary" icon={<Icon name="arrow-left" />} onClick={back}>Back</Button>}
            <div className="request-actions__end">
              {step < 3 ? <Button onClick={next}>Continue</Button> : <Button icon={<Icon name="send" />} onClick={() => setSent(true)}>Send request</Button>}
            </div>
          </div>
        </div>
      </Card>
    </div>
  );
}
