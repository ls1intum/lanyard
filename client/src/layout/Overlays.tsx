import type { ReactElement, ReactNode } from 'react';
import {
  Dialog,
  DialogBackdrop,
  DialogClose,
  DialogPopup,
  DialogPortal,
  DialogTitle,
  Menu,
  MenuLinkItem,
  MenuPopup,
  MenuPortal,
  MenuPositioner,
  MenuTrigger,
} from '@tumaet/ui-react';
import { Link } from 'react-router';

/** A modal dialog with a title, a close button and scrollable content, composed from the UI library's parts. */
export function ModalDialog({
  header,
  onClose,
  children,
}: {
  header: ReactNode;
  onClose: () => void;
  children: ReactNode;
}) {
  return (
    <Dialog
      open
      onOpenChange={(open) => {
        if (!open) onClose();
      }}
    >
      <DialogPortal>
        <DialogBackdrop />
        <DialogPopup size="small">
          <div className="tumaet-ui-dialog-header">
            <DialogTitle>{header}</DialogTitle>
            <DialogClose />
          </div>
          <div className="tumaet-ui-dialog-content">{children}</div>
        </DialogPopup>
      </DialogPortal>
    </Dialog>
  );
}

/** A dropdown menu opened by `trigger`, a native button element. */
export function DropdownMenu({
  trigger,
  align = 'start',
  children,
}: {
  trigger: ReactElement;
  align?: 'start' | 'end';
  children: ReactNode;
}) {
  return (
    <Menu>
      <MenuTrigger render={trigger} />
      <MenuPortal>
        <MenuPositioner side="bottom" align={align} sideOffset={4}>
          <MenuPopup>{children}</MenuPopup>
        </MenuPositioner>
      </MenuPortal>
    </Menu>
  );
}

/**
 * A menu entry that navigates inside the web client, so the query cache survives. It renders a native `<a>`, so
 * screen readers, Enter and modified clicks that open a new tab or window keep working.
 */
export function RouteMenuItem({ to, children }: { to: string; children: ReactNode }) {
  return (
    <MenuLinkItem closeOnClick render={<Link to={to} />}>
      {children}
    </MenuLinkItem>
  );
}
