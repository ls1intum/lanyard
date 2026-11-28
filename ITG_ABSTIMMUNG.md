# Request Access v3: Abgleich mit dem ITG-Entwurf

Stand: 26.11.2026 (Rollen und Struktur an das vereinfachte Datenmodell angepasst). Wir haben den Entwurf der ITG vom 28.10.2026 mit unseren Anforderungen und unserem Design verglichen und die Anforderungen zusammengeführt. Zeile für Zeile steht die Zuordnung in `REQUIREMENTS.md`, Abschnitt 12. Besonders wichtig: Bei den Laufzeiten sind wir strenger als euer Entwurf, das müsstet ihr ausdrücklich mittragen (siehe unten und Frage 4).

## Gemeinsamer Kern

Anmeldung nur über Keycloak, ein dauerhaft verknüpfter GitHub-Account, Antrag und Genehmigung durch einen Maintainer, Ablaufdatum mit automatischem Entzug, tägliche Prüfung gegen Zugänge am Tool vorbei, keine Übernahme bestehender Zugänge, GitHub App mit minimalen Rechten, Audit-Log, E-Mail-Erinnerungen, Slack später. Auch die Rahmenbedingungen übernehmen wir: Java, React, PostgreSQL, Container, CI-Veröffentlichung in GHCR, ADRs, AGENTS.md und Skills, vollständige Tests.

## Was wir von der ITG übernehmen

- **React** als Client (statt Angular). Die Oberfläche folgt den AET-UI/UX-Guidelines und nutzt TUM AET UI für React (`@tumaet/ui-react`, seit November 2026 auf npm) mit denselben Design-Tokens wie die Angular-Variante.
- **Genau eine Keycloak-Rolle**, die des Plattform-Admins. Er verknüpft GitHub-Organisationen, legt Projekte an und ernennt Maintainer, genehmigt und vergibt aber keine Zugänge, solange er nicht ausdrücklich Maintainer ist.
- **Abstrakte Ressourcen mit Connectoren** (GitHub-Team heute, später Slack-Kanal und Keycloak-Gruppe), Benachrichtigungskanäle und Antragsfelder erweiterbar.
- Direkt-Vergabe durch Maintainer an Personen, die schon in einem Projekt Zugang hatten, Zurückziehen von Anträgen, Freitext-Begründung, Verlängerungsanträge, die nach Ablauf offen bleiben, Offboarding und User löschen, Abgleich pro Ressource abschaltbar, Warnung mit Zahl der Betroffenen, E-Mail-Einstellungen pro Person, toolweit konfigurierbare Presets (1, 4, 6, 9, 12 Monate), Erinnerungen und Aufbewahrung des Audit-Logs, Audit-Log mit alten und neuen Werten.
- Fehlerbehandlung: Fehler werden transparent gemeldet und beim täglichen Abgleich erneut versucht.

## Was wir anders machen und warum

| Thema | ITG | Unser Vorschlag | Grund |
| --- | --- | --- | --- |
| Struktur | Beliebig tief verschachtelte Gruppen | Projekte mit ihren Ressourcen. Eine Organisation ist ein GitHub-Begriff: Die Teams eines Projekts liegen in einer GitHub-Organisation, auf Wunsch unter einem Eltern-Team des Projekts | Die Vererbung, mehrfach zugeordnete Ressourcen und das Berechnen der Soll-Mitgliedschaften verteuern den Kern. Eine Eltern-Beziehung lässt sich später nachrüsten. |
| Root-Maintainer | Eigene Keycloak-Rolle | Org-Admins sind die Owner der GitHub-Organisation; Lanyard liest sie von GitHub. Sie sind Maintainer aller Projekte der Organisation und ernennen deren Maintainer | Keycloak bleibt minimal, und GitHub verlangt ohnehin Owner in jeder Organisation. Lanyard ändert keine Owner. |
| Maintainer ernennen | Maintainer ernennen Maintainer | Nur der Plattform-Admin und die Org-Admins, nicht die Maintainer selbst | Maintainer sind wenige Mitarbeitende, die das außerhalb des Tools beim Admin anfragen. |
| Ablehnung | Optional mit Begründung | Immer mit Kommentar (Freitext) | Die Person soll wissen, was ihr fehlt, und kann neu beantragen. |
| GitHub-Zugriff | Teams und Orgs als Ressourcen | Zusätzlich Repo-Zuordnung mit festen Rollen (Developer Write, Maintainer Maintain) | Ohne Repo-Rollen weiß niemand, was ein Team darf. |
| Org-Mitgliedschaft am Ende | Bleibt bestehen, manuelles Aufräumen | Pro Organisation einstellbar, Standard automatische Entfernung | Wer nicht mehr in einem Projekt ist, soll nicht in der Org bleiben. Wer manuell möchte, kann das einstellen. |
| Fehler beim Entzug | Keine Wiederholung, nur der tägliche Abgleich | Wenige Wiederholungen mit wachsenden Pausen, dann Meldung bei jedem Lauf | Abgelaufene Zugänge sollen nicht bis zum nächsten Tag bestehen bleiben. Ein Mensch behebt die Ursache weiterhin. |
| Laufzeiten | Maintainer können länger und unbefristet vergeben | Weder länger noch unbefristet: Niemand genehmigt mehr als 12 Monate ab dem Antragstag, auch kein Maintainer und kein Plattform-Admin. Auch Maintainer werden befristet ernannt (höchstens 12 Monate, verlängerbar durch andere). Eine Laufzeit zur Auswahl zählt ab dem Tag, an dem die Person dem Team beitritt; ein festes Enddatum bleibt fest. In der ersten Iteration gilt jeder Developer-Zugang 12 Monate ab dem Team-Beitritt | Der Kern bleibt "zeitlich begrenzt", und eine Grenze ohne Ausnahme gilt für alle gleich. Wer länger braucht, beantragt eine Verlängerung. **Das ist strenger als euer Entwurf (AN-06, AN-11); ihr müsstet es mittragen.** |
| Dauer der Verlängerung | Nicht begrenzt | Ende höchstens 12 Monate ab dem Tag des Verlängerungsantrags, ohne Ausnahme | Sonst läuft ein Zugang durch Dauerverlängerung ewig. Auch das ist strenger als euer Entwurf. |
| GitHub-Einladungen | Nicht beschrieben | Ausstehende Einladungen mit Frist und Rücknahme | GitHub legt für Nicht-Mitglieder zuerst eine Einladung an, kein Zugang. |

## Was wir ergänzen

Verhaltenskodex und Richtlinien bestätigen (eine Richtlinie für alle Projekte) (bei einer Direkt-Vergabe bei der nächsten Anmeldung, erst danach beginnt der Zugang), Bild-Prüfung (der Maintainer sieht das GitHub-Bild), Trockenlauf-Modus und befristete Ausnahmen für Altbestände. Ohne diese würde der erste tägliche Abgleich alle bestehenden Mitglieder entfernen, weil nichts importiert wird.

## Zurückgestellt

Slack (Phase 3), Keycloak-Gruppen mit VM-Zugang (Phase 4), Support-Tickets über GitLab (Phase 5, noch nicht spezifiziert), Org-Owner verwaltet Lanyard nicht, es liest sie nur (sie sind die Org-Admins).

## Fragen an die ITG

1. Braucht ihr verschachtelte Gruppen wirklich, oder reichen Projekte mit ihren Teams in einer GitHub-Organisation, auf Wunsch unter einem Eltern-Team? Falls ja: für welchen Fall?
2. Kann die AET-Keycloak die Rolle `lanyard-admin` im Token liefern, und in welchem Claim stehen TUM-ID, Name und E-Mail?
3. Ist es für euch in Ordnung, dass die Org-Admins die Owner der GitHub-Organisation sind und dass der Plattform-Admin und die Org-Admins die Maintainer ernennen, nicht die Maintainer selbst?
4. Tragt ihr mit, dass niemand mehr als 12 Monate genehmigen kann, auch kein Maintainer im Einzelfall (strenger als AN-06 und AN-11)? Passt das auch für Mitarbeitende und Doktorierende, die dann regelmäßig verlängern?
