import { useState, type ReactNode } from 'react';
import { Button, Dialog } from '@tumaet/ui-react';
import { Icon } from '../icons';
import { endDateProblem, MaintEndDate } from './maint-ui';

/**
 * Dialog that asks for an end date and confirms: extend a membership, renew or appoint a maintainer, grant access directly.
 * The date can be at most `max` (12 months from today); nobody can approve a later date (REQ-2, MEM-3, PRJ-5).
 * Mount it only while it is needed (`{open && <MaintDateDialog .../>}`) so its fields start fresh each time.
 */
export function MaintDateDialog({ header, intro, label = 'New end date', confirmLabel, initial, max, extra, extraValid = true, onConfirm, onClose, idPrefix }: {
  header: string; intro: ReactNode; label?: string; confirmLabel: string; initial: Date | null; max: Date;
  extra?: (tried: boolean) => ReactNode; extraValid?: boolean; onConfirm: (end: Date) => void; onClose: () => void; idPrefix: string;
}) {
  const [end, setEnd] = useState<Date | null>(initial);
  const [tried, setTried] = useState(false);
  const submit = () => {
    setTried(true);
    if (!extraValid || endDateProblem(end, max)) return;
    onConfirm(end!);
  };
  return (
    <Dialog
      open
      size="small"
      header={header}
      onOpenChange={(o) => !o && onClose()}
      footer={<><Button severity="secondary" onClick={onClose}>Cancel</Button><Button icon={<Icon name="check" />} onClick={submit}>{confirmLabel}</Button></>}
    >
      <div className="maint-dialog-body">
        <div className="maint-dialog-intro">{intro}</div>
        {extra?.(tried)}
        <MaintEndDate id={`${idPrefix}-end`} label={label} value={end} onChange={setEnd} max={max} touched={tried || !!end} />
      </div>
    </Dialog>
  );
}
