# Lanyard: Erste Iteration (MVP)

Stand: 26.11.2026, angepasst an das vereinfachte Datenmodell vom 26.11.2026 (`DESIGN.md`, Abschnitt 7). Dieses Dokument beschreibt nur die erste Iteration: den einfachsten durchgängigen Ablauf, der den Kern von Lanyard liefert, nämlich zeitlich begrenzten GitHub-Zugang für verifizierte TUM-Accounts. Alles andere folgt in späteren Iterationen. Die vollständigen Anforderungen stehen in `REQUIREMENTS.md`, die IDs in Klammern verweisen dorthin.

## Ziel

Eine Studentin oder ein Student bekommt Zugang zu einem AET-Projekt auf GitHub, ein Maintainer entscheidet darüber, und der Zugang endet am vereinbarten Datum von selbst. Niemand muss dafür etwas von Hand in GitHub tun.

## Der Ablauf für Studierende

1. **Anmelden mit dem TUM-Account** über Keycloak (ACC-1).
2. **GitHub-Account verknüpfen** (ACC-2). Die Verknüpfung ist dauerhaft, und die GitHub-ID kommt vom GitHub-Login, nie vom Client.
3. **GitHub-Bild bestätigen** (ACC-4): Die Person bestätigt, dass ihr Bild auf GitHub sie erkennbar zeigt.
4. **Verhaltenskodex bestätigen** (COC-1 bis COC-3). Der Text kommt von einer öffentlichen AET-Webseite, die Zustimmung wird mit Version und Zeitpunkt gespeichert.
5. **Zugang beantragen** (REQ-1, REQ-2): Projekt wählen. Beantragt wird immer die Rolle Developer. Eine Laufzeit wählt man in dieser Iteration nicht: Der Zugang gilt 12 Monate ab dem Tag, an dem die Person dem Developer-Team beitritt, also die Einladung annimmt. Wer die Einladung später annimmt, verliert keine Zeit.

## Die Entscheidung und der Zugang auf GitHub

- Ein Maintainer des Projekts prüft den Antrag mit dem GitHub-Bild und genehmigt ihn oder lehnt ihn mit einem Kommentar ab (REQ-3). Niemand entscheidet über den eigenen Antrag.
- Bei Genehmigung lädt Lanyard die Person über die GitHub App in die Organisation und in das Developer-Team des Projekts ein (REQ-4). Das Developer-Team hat Write auf den Repositories des Projekts. Sobald die Person die Einladung annimmt, ist der Zugang aktiv.

## Das Ende des Zugangs

- Am Enddatum entfernt Lanyard die Person aus dem Team und, wenn sie in keinem anderen Projekt der Organisation mehr ist, aus der Organisation (MEM-2).
- Schlägt etwas bei GitHub fehl, wird die Aufgabe täglich erneut versucht. Ein Fehler bleibt also nicht unbemerkt liegen.

## Einrichtung durch Plattform-Admins

Ohne Einrichtung gibt es nichts zu beantragen. Dafür gibt es in der ersten Iteration kleine Admin-Bildschirme:

- **GitHub-Organisation verknüpfen** (ORG-2, ORG-3, ORG-6): Der Admin trägt die GitHub-Organisation ein, eine Anleitung führt den GitHub-Owner durch die Installation der GitHub App, und Lanyard prüft die Installation.
- **Projekt anlegen** (PRJ-2 bis PRJ-4, PRJ-10): mit Zuordnung der Repositories und den zwei Teams (Developer, Maintainer) mit festen Rollen, auf Wunsch unter einem Eltern-Team des Projekts. Developer bekommen Write, Maintainer bekommen Maintain.
- **Maintainer ernennen** (PRJ-5): immer mit Enddatum, höchstens 12 Monate. In dieser Iteration ernennt nur der Plattform-Admin; Maintainer können keine Maintainer ernennen. Wer Maintainer werden soll, fragt den Plattform-Admin außerhalb des Tools.
- **Öffentliche Liste** der Organisationen und Projekte (ORG-1, PRJ-1): Hier wählen Studierende das Projekt aus.
- Der Plattform-Admin (Lanyard-Admin) ist die einzige Keycloak-Rolle (`lanyard-admin`, ORG-7). Maintainer liegen in Lanyard. Org-Admins sind die Owner der GitHub-Organisation und kommen erst nach dieser Iteration.

## Datenmodell

Die Iteration nutzt aus dem Klassendiagramm in `DESIGN.md`, Abschnitt 7.1: `UserAccount` mit `LinkedAccount`, `Grant` mit `ConductAcceptance`, `Membership` (Developer und Maintainer), `Project` mit `GitHubResource`, `GitHubTeam` und `GitHubRepository`, und `GitHubOrg`. Dazu `ProvisioningTask` und `AuditEvent` aus Abschnitt 7.2. `SlackResource`, `MonitoringResource` und alles aus Abschnitt 7.3 kommen später.

## Was in dieser Iteration bewusst fehlt

Die folgenden Punkte kommen in genau dieser Reihenfolge danach:

1. Org-Admins (die Owner der GitHub-Organisation, von GitHub gelesen) und Übernahme bestehender Teams mit Vergleich (ORG-4).
2. Verlängerungen, Laufzeiten zur Auswahl und Frist für GitHub-Einladungen (MEM-3, REQ-2).
3. Erkennung von Zugängen am Tool vorbei, Trockenlauf und befristete Ausnahmen für Altbestände (PRJ-6, LEG-1).
4. Übersicht über alle Mitglieder (OVW-1).
5. Danach Phase 2: alle E-Mails und Erinnerungen (außer Fehlermeldungen an Admins), der wöchentliche Überblick, Direkt-Vergabe, Zurückziehen von Anträgen, Suche und Filter im Audit-Log, Richtlinien (eine für alle Projekte), Archivieren und Löschen von Projekten, Offboarding von Personen.

Das Audit-Log wird schon in dieser Iteration geschrieben, damit spätere Bildschirme nur noch lesen müssen.

## Was die Iteration einlöst

Die Iteration deckt die Kernforderungen ab: nur Anmeldung über Keycloak, ein dauerhaft verknüpfter GitHub-Account, Antrag und Genehmigung durch einen Maintainer, ein Ablaufdatum mit automatischem Entzug und eine GitHub App mit minimalen Rechten. Jeder Teil davon gehört auch zur vollständigen ersten Phase, es geht also nichts verloren oder muss neu gebaut werden.

## Bausteine

| Schritt | Was entsteht |
| --- | --- |
| C0 Grundgerüst | Repository, beide Builds, Compose-Stack, Datenbankmigrationen, CI mit Veröffentlichung der Images, erste Version des React-API-Client-Generators |
| C1 Anmeldung | Keycloak-Login, `lanyard-admin` aus dem Token, dauerhafte GitHub-Verknüpfung, Bildbestätigung, Maintainer mit Enddatum |
| C2 Einrichtung | Hintergrund-Worker, GitHub-Team-Connector, GitHub-Organisation mit Installationsprüfung, öffentliche Liste, Projekte mit Teams |
| C3 Antrag | Verhaltenskodex, Antrag (12 Monate ab Team-Beitritt), Prüfliste für Maintainer mit Bild, Genehmigung oder Ablehnung mit Kommentar, Einladung und Team-Mitgliedschaft |
| C4 Zeitlimit | Ablauf-Job, Entfernung aus Team und Organisation, tägliche Wiederholung fehlgeschlagener Aufgaben |

Die Reihenfolge und der Zusammenhang mit den späteren Abschnitten stehen in `PROJECT_LAYOUT.md`, Abschnitt 6.

## Offen, bevor die Iteration beginnen kann

- Die Adresse der AET-Seite mit dem Verhaltenskodex (COC-2).
- Die Antwort der ITG, ob die AET-Keycloak `lanyard-admin` sowie TUM-ID, Name und E-Mail im Token liefern kann (Frage 2 im Abgleich).
- Die Prüfung einiger GitHub-App-Punkte an einer Staging-App (`GITHUB_APP.md`).
