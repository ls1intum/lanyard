import { useState } from 'react';
import { Button, Checkbox, Dialog, EmptyState, FormField, List, ListItem, ListItemAction, Message, Tag, Textarea } from '@tumaet/ui-react';
import type { PageMeta } from '../pages';
import { Icon } from '../icons';
import { MaintAvatar, MaintRoot, endDateProblem, MaintEndDate, useNotice } from '../components/maint-ui';
import { REQUESTS, TODAY, daysBetween, fmtDate, maxFrom, plural, type RequestItem } from '../components/maint-data';

export const meta: PageMeta = {
  title: 'Requests for Hyperion', role: 'maintainer', current: 'manage', side: 'project', sideActive: 'review',
  description: 'Review access requests and extension requests for the Hyperion project.',
};

const KIND = {
  new: { sev: 'info', text: 'New access' },
  extension: { sev: 'warn', text: 'Extension' },
  late: { sev: 'warn', text: 'Extension, access ended' },
} as const;
const KindTag = ({ kind }: { kind: RequestItem['kind'] }) => <Tag severity={KIND[kind].sev}>{KIND[kind].text}</Tag>;
/** Flag for a person who was offboarded earlier (D5): an icon and text, never colour alone. */
const OffboardedFlag = ({ on }: { on: Date }) => (
  <span className="review-flag small"><Icon name="alert-triangle" size="sm" />Offboarded on {fmtDate(on)}</span>
);

function Picture({ initials, label, handle, missing }: { initials?: string; label: string; handle?: string; missing?: string }) {
  return (
    <figure className="review-pic">
      {initials ? <MaintAvatar initials={initials} size="xl" /> : <span className="review-pic__none" aria-hidden="true"><Icon name="camera" size="lg" /></span>}
      <figcaption>
        <strong>{label}</strong>
        {handle ? <a className="small maint-link" href="#">Open {handle} <Icon name="external-link" size="sm" /></a> : <span className="small muted">{missing}</span>}
      </figcaption>
    </figure>
  );
}

/** A rejection always has a comment; there is no fixed list of reasons (REQ-3). */
function RejectDialog({ req, onClose, onReject }: { req: RequestItem; onClose: () => void; onReject: () => void }) {
  const [comment, setComment] = useState('');
  const [tried, setTried] = useState(false);
  const submit = () => {
    setTried(true);
    if (comment.trim()) onReject();
  };
  return (
    <Dialog open size="small" header={`Reject the request of ${req.name}?`} onOpenChange={(o) => !o && onClose()}
      footer={<><Button severity="secondary" onClick={onClose}>Cancel</Button><Button severity="danger" icon={<Icon name="x" />} onClick={submit}>Reject request</Button></>}>
      <div className="maint-dialog-body">
        <p>{req.name.split(' ')[0]} sees your comment, but not who decided, and can send a new request.</p>
        <FormField label="Comment" controlId="reject-comment" required invalid={tried && !comment.trim()} error="Write why you reject the request." hint="Say why, and what to change before the next request, for example the GitHub picture.">
          <Textarea id="reject-comment" rows={4} maxLength={500} value={comment} onChange={(e) => setComment(e.target.value)} />
        </FormField>
      </div>
    </Dialog>
  );
}

function Detail({ req, onDecide }: { req: RequestItem; onDecide: (text: string) => void }) {
  const first = req.name.split(' ')[0];
  const [confirmed, setConfirmed] = useState(false);
  const [end, setEnd] = useState<Date | null>(req.end);
  const [tried, setTried] = useState(false);
  const [rejecting, setRejecting] = useState(false);
  const max = maxFrom(req.sent);
  const maxText = '12 months from the day of the request';
  const approve = () => {
    setTried(true);
    if (endDateProblem(end, max, TODAY, maxText)) return;
    onDecide(
      req.kind === 'late'
        ? `Approved. ${req.name} is back in the Hyperion developers team with a new membership until ${fmtDate(end!)}.`
        : req.kind === 'extension'
          ? `Approved. The access of ${req.name} now ends on ${fmtDate(end!)}.`
          : `Approved. GitHub sends ${req.name} an invitation. Access ends on ${fmtDate(end!)}.`,
    );
  };
  const ago = req.currentEnd ? daysBetween(req.currentEnd, TODAY) : 0;
  return (
    <section className="review-detail" aria-labelledby="review-detail-h">
      <div className="cluster cluster--between">
        <h2 id="review-detail-h">{req.name}</h2>
        <KindTag kind={req.kind} />
      </div>

      {req.offboarded && (
        <Message severity="warn" icon={<Icon name="alert-triangle" />}>
          <strong>Offboarded on {fmtDate(req.offboarded)}.</strong> A platform admin ended all access of {first} on that day. Offboarding is not a ban: {first} can request access again, and you decide as for any other request.
        </Message>
      )}
      {req.kind === 'late' && (
        <Message severity="warn" icon={<Icon name="alert-triangle" />}>
          <strong>The membership ended on {fmtDate(req.currentEnd!)}, {plural(ago, 'day', 'days')} ago.</strong> {first} asked for the extension before that and the request stayed open.
          If you approve, {first} joins the Hyperion developers team again as a <strong>new membership</strong> that starts today, {fmtDate(TODAY)}, and ends on {end ? fmtDate(end) : 'the date you set'}. {first} had no access in between.
        </Message>
      )}
      {req.kind === 'extension' && (
        <Message severity="info" icon={<Icon name="info-circle" />}>
          This extends a running membership. If you approve, the end date moves from {fmtDate(req.currentEnd!)} to {end ? fmtDate(end) : 'the date you set'}. {first} keeps access without a break.
        </Message>
      )}

      <div className="review-pics">
        <Picture initials={req.initials} label="GitHub picture" handle={`@${req.gh}`} />
        {req.slack ? <Picture initials={req.initials} label="Slack picture" handle="in Slack" /> : <Picture label="Slack picture" missing="No Slack account linked. This is optional." />}
      </div>

      <dl className="review-facts">
        <dt>TUM ID</dt><dd>{req.tum}</dd>
        <dt>GitHub account</dt><dd><a className="maint-link" href="#">@{req.gh} <Icon name="external-link" size="sm" /></a></dd>
        <dt>Request sent</dt><dd>{fmtDate(req.sent)}</dd>
        <dt>Requested period</dt><dd>{req.period}</dd>
        {req.currentEnd && <dt>{req.kind === 'late' ? 'Membership ended' : 'Current end date'}</dt>}
        {req.currentEnd && <dd>{fmtDate(req.currentEnd)}</dd>}
        <dt>Other projects</dt>
        <dd>
          {req.others.length === 0 ? (
            <span className="muted">No other memberships.</span>
          ) : (
            <ul className="review-others">
              {req.others.map((o) => (
                <li key={o.project}>{o.project}: {o.status.toLowerCase()}, {o.dates}</li>
              ))}
            </ul>
          )}
        </dd>
        <dt>Justification</dt><dd><blockquote className="review-quote">{req.justification}</blockquote></dd>
        <dt>Rules</dt><dd className="maint-link"><Icon name="circle-check" size="sm" /> Accepted the AET code of conduct and the AET guidelines</dd>
      </dl>

      <div className="review-decide">
        <h3>Your decision</h3>
        <MaintEndDate
          id={`end-${req.id}`}
          label={req.kind === 'late' ? 'End of the new membership' : 'End date'}
          value={end}
          onChange={setEnd}
          max={max}
          maxText={maxText}
          touched={tried || !!end}
          hint={req.kind === 'new' && !req.period.startsWith('Until')
            ? `${req.period} count from the day ${first} joins the developers team: ${fmtDate(req.end)} if that is today. You can set an end date instead, up to ${fmtDate(max)}. Nobody can approve more than 12 months from the day of the request.`
            : `The request gives ${fmtDate(req.end)}. You can choose another date up to ${fmtDate(max)}. Nobody can approve more than 12 months from the day of the request.`}
        />
        <label className="review-confirm">
          <Checkbox checked={confirmed} onChange={setConfirmed} aria-describedby={confirmed ? undefined : 'review-confirm-hint'} />
          <span><strong>The GitHub picture shows {first}'s face.</strong><span className="muted"> Check that it fits the person you expect{req.slack ? ', also in the Slack picture' : ''}. Approve only if you are sure.</span></span>
        </label>
        {!confirmed && <p className="maint-hint" id="review-confirm-hint"><Icon name="info-circle" size="sm" />Confirm the picture to approve this request.</p>}
        <div className="cluster">
          <Button icon={<Icon name="check" />} disabled={!confirmed} onClick={approve}>Approve request</Button>
          <Button severity="danger" variant="outlined" icon={<Icon name="x" />} onClick={() => setRejecting(true)}>Reject request</Button>
        </div>
      </div>
      {rejecting && <RejectDialog req={req} onClose={() => setRejecting(false)} onReject={() => onDecide(`Rejected. ${first} sees your comment and can send a new request.`)} />}
    </section>
  );
}

export default function Review() {
  const [queue, setQueue] = useState(REQUESTS);
  const [sel, setSel] = useState(REQUESTS[0]!.id);
  const [notice, say] = useNotice();
  const current = queue.find((r) => r.id === sel) ?? queue[0];
  const decide = (text: string) => {
    if (!current) return;
    const rest = queue.filter((r) => r.id !== current.id);
    setQueue(rest);
    setSel(rest[0]?.id ?? '');
    say(text);
  };
  return (
    <MaintRoot>
      <div className="container page">
        <div className="page-head">
          <h1>Requests for Hyperion</h1>
          <p>{queue.length ? `${plural(queue.length, 'request is', 'requests are')} waiting for you. One maintainer is enough to decide.` : 'Nothing is waiting for you.'}</p>
        </div>
        {notice}
        {current ? (
          <div className="review-split">
            <div>
              <h2 className="sr-only" id="review-queue-h">Waiting requests</h2>
              <List aria-labelledby="review-queue-h">
                {queue.map((r) => (
                  <ListItem key={r.id}>
                    <ListItemAction active={r.id === current.id} onClick={() => setSel(r.id)}>
                      <span className="review-queue__row">
                        <MaintAvatar initials={r.initials} />
                        <span className="review-queue__text">
                          <strong>{r.name}</strong>
                          <span className="small muted">Sent {fmtDate(r.sent)}</span>
                          <KindTag kind={r.kind} />
                          {r.offboarded && <OffboardedFlag on={r.offboarded} />}
                        </span>
                        <Icon name="chevron-right" size="sm" />
                      </span>
                    </ListItemAction>
                  </ListItem>
                ))}
              </List>
            </div>
            <Detail key={current.id} req={current} onDecide={decide} />
          </div>
        ) : (
          <EmptyState title="All caught up" icon={<Icon name="circle-check" size="lg" />} description="New requests and extension requests for Hyperion show up here." />
        )}
      </div>
    </MaintRoot>
  );
}
