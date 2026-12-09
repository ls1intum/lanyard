import { useEffect, useId, useState } from 'react';
import type { KeyboardEvent } from 'react';
import { FormField, Input } from '@tumaet/ui-react';
import { ErrorMessage } from '../common';

/** A person the TUM ID lookup found (spec 019). */
export interface FoundPerson {
  tumId: string;
  name?: string | undefined;
  email?: string | undefined;
  githubLogin?: string | undefined;
  /** Why the person cannot be picked; shown beside them. */
  unavailable?: string | undefined;
}

export type DirectoryState = 'SEARCHED' | 'UNAVAILABLE' | 'NOT_CONFIGURED';

export interface Lookup {
  /** The trimmed text the results belong to. */
  term: string;
  people?: readonly FoundPerson[] | undefined;
  directory?: DirectoryState | undefined;
  searching: boolean;
  error?: unknown;
}

/** Waits until the text stops changing, so the lookup does not run on every keystroke. */
export function useSettled(value: string, delay = 250) {
  const [settled, setSettled] = useState(value);
  useEffect(() => {
    const timer = setTimeout(() => {
      setSettled(value);
    }, delay);
    return () => {
      clearTimeout(timer);
    };
  }, [value, delay]);
  return settled;
}

const directoryNotes: Partial<Record<DirectoryState, string>> = {
  NOT_CONFIGURED:
    'Only people who have used Lanyard are listed. The TUM directory is not connected.',
  UNAVAILABLE: 'The TUM directory did not answer. Only people who have used Lanyard are listed.',
};

function details(person: FoundPerson) {
  return [person.tumId, person.email, person.githubLogin && `@${person.githubLogin}`]
    .filter(Boolean)
    .join(' · ');
}

/**
 * A text field for a person's TUM ID that lists the matching people below it while typing (spec 019).
 * Choosing a person puts their TUM ID into the field; any other text stays as typed.
 */
export function TumIdField({
  label,
  value,
  onChange,
  onChoose,
  lookup,
  hint = 'Type a TUM ID or a name to look the person up.',
  nobodyFound = (term) => `Nobody found for “${term}”.`,
  required = false,
}: {
  label: string;
  value: string;
  onChange: (text: string) => void;
  onChoose?: (person: FoundPerson) => void;
  lookup: Lookup;
  hint?: string;
  nobodyFound?: (term: string) => string;
  required?: boolean;
}) {
  const listId = useId();
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(-1);
  const [chosen, setChosen] = useState<FoundPerson>();
  const term = value.trim();
  const current = lookup.term === term;
  const people = current ? (lookup.people ?? []) : [];
  const waiting = term.length >= 2 && (!current || lookup.searching);
  const expanded = open && term.length >= 2;
  const note = current && lookup.directory ? directoryNotes[lookup.directory] : undefined;
  const optionId = (index: number) => `${listId}-option-${String(index)}`;

  function choose(person: FoundPerson) {
    if (person.unavailable) return;
    setChosen(person);
    onChange(person.tumId);
    onChoose?.(person);
    setOpen(false);
    setActive(-1);
  }

  function move(step: number) {
    const count = people.length;
    // The next pickable person in that direction, wrapping around; none when nobody can be picked.
    const start = active >= 0 ? active : step > 0 ? -1 : count;
    const next = Array.from(
      { length: count },
      (_, tries) => (start + step * (tries + 1) + count * 2) % count,
    ).find((index) => !people[index]?.unavailable);
    if (next !== undefined) setActive(next);
  }

  function onKeyDown(event: KeyboardEvent<HTMLInputElement>) {
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      setOpen(true);
      move(event.key === 'ArrowDown' ? 1 : -1);
    } else if (event.key === 'Enter' && expanded && people[active]) {
      event.preventDefault();
      choose(people[active]);
    } else if (event.key === 'Escape' && expanded) {
      event.preventDefault();
      setOpen(false);
      setActive(-1);
    }
  }

  const selected = chosen?.tumId === term ? chosen : undefined;
  const shown =
    expanded && (people.length > 0 || waiting || Boolean(note) || lookup.people !== undefined);
  const status = waiting
    ? 'Searching…'
    : current && term.length >= 2 && lookup.people
      ? people.length === 0
        ? nobodyFound(term)
        : `${String(people.length)} ${people.length === 1 ? 'person' : 'people'} found.`
      : '';

  return (
    <div className="stack tum-id-field">
      <FormField
        label={label}
        required={required}
        hint={
          selected
            ? `Chosen: ${[selected.name, selected.email].filter(Boolean).join(' · ') || selected.tumId}`
            : hint
        }
      >
        {(field) => (
          <div className="tum-id-control">
            <Input
              {...field}
              required={required}
              value={value}
              role="combobox"
              autoComplete="off"
              spellCheck={false}
              aria-autocomplete="list"
              aria-expanded={shown}
              aria-controls={listId}
              aria-activedescendant={shown && active >= 0 ? optionId(active) : undefined}
              onChange={(event) => {
                onChange(event.currentTarget.value);
                setOpen(true);
                setActive(-1);
              }}
              onFocus={() => {
                setOpen(true);
              }}
              onBlur={() => {
                setOpen(false);
                setActive(-1);
              }}
              onKeyDown={onKeyDown}
            />
            <div className="tum-id-popup" hidden={!shown}>
              <ul id={listId} role="listbox" aria-label={`People matching ${term || label}`}>
                {people.map((person, index) => (
                  <li
                    key={person.tumId}
                    id={optionId(index)}
                    role="option"
                    aria-selected={index === active}
                    aria-disabled={person.unavailable ? true : undefined}
                    className="tum-id-option"
                    // Keeps the focus in the field, so the click lands before the blur closes the list.
                    onMouseDown={(event) => {
                      event.preventDefault();
                    }}
                    onMouseEnter={() => {
                      if (!person.unavailable) setActive(index);
                    }}
                    onClick={() => {
                      choose(person);
                    }}
                  >
                    <span className="tum-id-option-name">{person.name ?? person.tumId}</span>
                    <span className="muted small">
                      {details(person)}
                      {person.unavailable && ` · ${person.unavailable}`}
                    </span>
                  </li>
                ))}
              </ul>
              {status && people.length === 0 && <p className="tum-id-note muted small">{status}</p>}
              {note && !waiting && <p className="tum-id-note muted small">{note}</p>}
            </div>
          </div>
        )}
      </FormField>
      {current && <ErrorMessage error={lookup.error} />}
      <p role="status" className="visually-hidden">
        {expanded ? status : ''}
      </p>
    </div>
  );
}
