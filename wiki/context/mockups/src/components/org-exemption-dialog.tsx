import { useState } from 'react';
import { Button, DatePicker, Dialog, FormField, Input, Select, Textarea } from '@tumaet/ui-react';
import { addDays, daysBetween, fmt, MAX_END, TODAY } from './dates';
import { PROJECTS, type Exemption } from './org-data';

const TYPES = ['Team', 'Person'];
const SCOPES = ['All mapped repositories', ...PROJECTS.flatMap((p) => p.repos.map((r) => `ls1intum/${r}`))];

/** Dialog to add a legacy exemption (LEG-1): a team or a person who keeps their old access until an end date. */
export function OrgExemptionDialog({ onClose, onAdd }: { onClose: () => void; onAdd: (e: Exemption) => void }) {
  const [type, setType] = useState<string>('Team');
  const [subject, setSubject] = useState('');
  const [scope, setScope] = useState<string>(SCOPES[0]!);
  const [end, setEnd] = useState<Date | null>(null);
  const [reason, setReason] = useState('');
  const [tried, setTried] = useState(false);

  const subjectError = !subject.trim() ? (type === 'Team' ? 'Enter the name of the GitHub team.' : 'Enter the GitHub login of the person.') : '';
  const endError = !end ? 'Choose an end date.' : daysBetween(TODAY, end) < 1 ? 'The end date must be in the future.' : end > MAX_END ? `The end date can be at most ${fmt(MAX_END)}.` : '';

  const submit = () => {
    setTried(true);
    if (subjectError || endError || !end) return;
    const name = subject.trim();
    onAdd({
      id: `e${Date.now()}`, type: type as Exemption['type'], scope, end, by: 'Sophie Krause', added: TODAY, reason: reason.trim() || 'No reason given',
      subject: type === 'Person' && !name.startsWith('@') ? `@${name}` : name,
    });
  };

  return (
    <Dialog
      open
      onOpenChange={(o) => !o && onClose()}
      header="Add a legacy exemption"
      footer={
        <>
          <Button severity="secondary" onClick={onClose}>Cancel</Button>
          <Button onClick={submit}>Add exemption</Button>
        </>
      }
    >
      <div className="org-dialog-body">
        <p className="small muted">The access of this team or person is not removed until the end date. Use it for the transition, until everyone has requested access in Lanyard.</p>
        <FormField label="Kind" controlId="ex-type">
          <Select id="ex-type" options={TYPES} value={type} onChange={(v) => v && setType(v as string)} />
        </FormField>
        <FormField label={type === 'Team' ? 'GitHub team' : 'GitHub login'} required invalid={tried && !!subjectError} error={subjectError} hint={type === 'Team' ? 'For example legacy-dev' : 'For example @thesis-student-2024'}>
          <Input value={subject} onChange={(e) => setSubject(e.target.value)} required />
        </FormField>
        <FormField label="Applies to" controlId="ex-scope">
          <Select id="ex-scope" options={SCOPES} value={scope} filter filterAriaLabel="Search repositories" onChange={(v) => v && setScope(v as string)} />
        </FormField>
        <FormField label="Ends on" controlId="ex-end" required invalid={tried && !!endError} error={endError} hint={`Latest possible date: ${fmt(MAX_END)}`}>
          <DatePicker id="ex-end" dateOnly value={end} onChange={setEnd} min={addDays(TODAY, 1)} max={MAX_END} aria-invalid={tried && !!endError} aria-required />
        </FormField>
        <FormField label="Reason" hint="Shown in the list and in the audit log.">
          <Textarea rows={2} value={reason} onChange={(e) => setReason(e.target.value)} />
        </FormField>
      </div>
    </Dialog>
  );
}
