import type { ReactNode } from 'react';

import { Page } from '../common';

// Generated from legal/legal-facts.yaml (AET legal docs skill). Change the facts first, then this text and legal/vt.md.
// The German texts are legally binding; the English texts are translations.

const MAILBOX = 'it-admins@aet.cit.tum.de';

function Part({ title, children }: { title: string; children: ReactNode }) {
  return (
    <section>
      <h3>{title}</h3>
      {children}
    </section>
  );
}

function Lines({ children }: { children: ReactNode[] }) {
  return (
    <p>
      {children.map((line, index) => (
        <span key={index}>
          {index > 0 && <br />}
          {line}
        </span>
      ))}
    </p>
  );
}

function Mailbox() {
  return <a href={`mailto:${MAILBOX}`}>{MAILBOX}</a>;
}

function LanguageLinks({ german, english }: { german: string; english: string }) {
  return (
    <p>
      <a href={`#${german}`} lang="de">
        Deutsch
      </a>
      {' · '}
      <a href={`#${english}`}>English</a>
    </p>
  );
}

/** The legal notice (Impressum), reachable without signing in. */
export function LegalNoticePage() {
  return (
    <Page title="Legal notice" narrow>
      <div className="stack legal-text">
        <LanguageLinks german="impressum" english="legal-notice-en" />
        <article lang="de" id="impressum" className="stack">
          <h2>Impressum</h2>
          <Part title="Herausgeber">
            <Lines>
              {[
                'Technische Universität München',
                'Postanschrift: Arcisstraße 21, 80333 München',
                'Telefon: +49 89 289-01',
                'Telefax: +49 89 289-22000',
              ]}
            </Lines>
          </Part>
          <Part title="Vertretungsberechtigt">
            <p>
              Die Technische Universität München wird gesetzlich vertreten durch den Präsidenten
              Prof. Dr. Thomas F. Hofmann.
            </p>
          </Part>
          <Part title="Umsatzsteuer-Identifikationsnummer">
            <p>DE811193231 (gemäß § 27a Umsatzsteuergesetz, UStG)</p>
          </Part>
          <Part title="Verantwortlich für den Inhalt">
            <Lines>{['Prof. Dr. Stephan Krusche', 'Boltzmannstraße 3', '85748 Garching']}</Lines>
          </Part>
          <Part title="Nutzungsbedingungen">
            <p>
              Texte, Bilder, Grafiken sowie die Gestaltung dieser Internetseiten können dem
              Urheberrecht unterliegen. Nicht urheberrechtlich geschützt sind nach § 5 des
              Urheberrechtsgesetzes (UrhG) Gesetze, Verordnungen, amtliche Erlasse und
              Bekanntmachungen sowie Entscheidungen und amtlich verfasste Leitsätze zu
              Entscheidungen und andere amtliche Werke, die im amtlichen Interesse zur allgemeinen
              Kenntnisnahme veröffentlicht worden sind, mit der Einschränkung, dass die Bestimmungen
              über Änderungsverbot und Quellenangabe in § 62 Abs. 1 bis 3 und § 63 Abs. 1 und 2 UrhG
              entsprechend anzuwenden sind.
            </p>
            <p>
              Als Privatperson dürfen Sie urheberrechtlich geschütztes Material zum privaten und
              sonstigen eigenen Gebrauch im Rahmen des § 53 UrhG verwenden. Eine Vervielfältigung
              oder Verwendung von Objekten wie Bildern, Diagrammen, Tönen oder Texten in anderen
              elektronischen oder gedruckten Publikationen ist ohne unsere Zustimmung nicht
              gestattet. Die Zustimmung erteilt auf Anfrage die für den Inhalt verantwortliche
              Person. Der Nachdruck und die Auswertung von Pressemitteilungen und Reden sind mit
              Quellenangabe allgemein gestattet. Weiterhin können Texte, Bilder, Grafiken und
              sonstige Dateien ganz oder teilweise dem Urheberrecht Dritter unterliegen. Auch über
              das Bestehen möglicher Rechte Dritter geben die für den Inhalt verantwortlichen
              Personen nähere Auskünfte.
            </p>
          </Part>
          <Part title="Haftungsausschluss">
            <p>
              Alle auf dieser Internetseite bereitgestellten Informationen wurden nach bestem Wissen
              und Gewissen erarbeitet und geprüft. Eine Gewähr für die Aktualität, Richtigkeit,
              Vollständigkeit und Verfügbarkeit der bereitgestellten Informationen kann jedoch nicht
              übernommen werden. Ein Vertragsverhältnis mit den Nutzerinnen und Nutzern dieser
              Internetseite kommt nicht zustande.
            </p>
            <p>
              Wir haften nicht für Schäden, die durch die Nutzung dieser Internetseite entstehen.
              Dieser Haftungsausschluss gilt nicht, soweit die Vorschriften des § 839 BGB (Haftung
              bei Amtspflichtverletzung) einschlägig sind. Für etwaige Schäden, die beim Aufrufen
              oder Herunterladen von Daten durch Schadsoftware oder bei der Installation oder
              Nutzung von Software verursacht werden, übernehmen wir keine Haftung.
            </p>
            <p>
              Soweit im Einzelfall erforderlich: Der Haftungsausschluss gilt nicht für
              Informationen, die in den Anwendungsbereich der Richtlinie 2006/123/EG des
              Europäischen Parlaments und des Rates fallen. Für diese Informationen wird die
              Richtigkeit und Aktualität gewährleistet.
            </p>
          </Part>
          <Part title="Links">
            <p>
              Von unseren eigenen Inhalten sind Querverweise („Links“) auf die Webseiten anderer
              Anbieter zu unterscheiden. Durch diese Links ermöglichen wir lediglich den Zugang zur
              Nutzung fremder Inhalte. Bei der erstmaligen Verlinkung auf diese Internetangebote
              haben wir diese fremden Inhalte daraufhin überprüft, ob durch sie eine mögliche
              zivilrechtliche oder strafrechtliche Verantwortlichkeit ausgelöst wird. Eine ständige
              Überprüfung der fremden Inhalte auf Veränderungen ist uns jedoch nicht möglich, daher
              können wir dafür keine Verantwortung übernehmen. Für illegale, fehlerhafte oder
              unvollständige Inhalte und insbesondere für Schäden, die aus der Nutzung oder
              Nichtnutzung von Informationen Dritter entstehen, haftet allein der jeweilige Anbieter
              der Seite.
            </p>
          </Part>
        </article>

        <article id="legal-notice-en" className="stack">
          <h2>Legal notice (English translation)</h2>
          <Part title="Publisher">
            <Lines>
              {[
                'Technical University of Munich',
                'Postal address: Arcisstrasse 21, 80333 Munich, Germany',
                'Telephone: +49 89 289-01',
                'Fax: +49 89 289-22000',
              ]}
            </Lines>
          </Part>
          <Part title="Authorized to represent">
            <p>
              The Technical University of Munich is legally represented by the President Prof. Dr.
              Thomas F. Hofmann.
            </p>
          </Part>
          <Part title="VAT identification number">
            <p>DE811193231 (in accordance with § 27a of the German VAT Act, UStG)</p>
          </Part>
          <Part title="Responsible for content">
            <Lines>{['Prof. Dr. Stephan Krusche', 'Boltzmannstrasse 3', '85748 Garching']}</Lines>
          </Part>
          <Part title="Terms of use">
            <p>
              Texts, images, graphics as well as the design of these Internet pages may be subject
              to copyright. The following are not protected by copyright according to § 5 of the
              German Copyright Act (Urheberrechtsgesetz, UrhG): laws, ordinances, official decrees
              and announcements as well as decisions and officially written guidelines for decisions
              and other official works that have been published in the official interest for general
              knowledge, with the restriction that the provisions on prohibition of modification and
              indication of source in Section 62 (1) to (3) and Section 63 (1) and (2) UrhG apply
              accordingly.
            </p>
            <p>
              As a private individual, you may use copyrighted material for private and other
              personal use within the scope of Section 53 UrhG. Any duplication or use of objects
              such as images, diagrams, sounds or texts in other electronic or printed publications
              is not permitted without our agreement. This consent will be granted upon request by
              the person responsible for the content. The reprinting and evaluation of press
              releases and speeches are generally permitted with reference to the source.
              Furthermore, texts, images, graphics and other files may be subject in whole or in
              part to the copyright of third parties. The persons responsible for the content will
              also provide more detailed information on the existence of possible third-party
              rights.
            </p>
          </Part>
          <Part title="Liability disclaimer">
            <p>
              The information provided on this website has been collected and verified to the best
              of our knowledge and belief. However, there will be no warranty that the information
              provided is up to date, correct, complete, and available. There is no contractual
              relationship with users of this website.
            </p>
            <p>
              We accept no liability for any loss or damage caused by using this website. The
              exclusion of liability does not apply where the provisions of the German Civil Code
              (BGB) on liability in case of breach of official duty are applicable (§ 839 BGB). We
              accept no liability for any loss or damage caused by malware when accessing or
              downloading data or the installation or use of software from this website.
            </p>
            <p>
              Where necessary in individual cases: the exclusion of liability does not apply to
              information governed by Directive 2006/123/EC of the European Parliament and of the
              Council. This information is guaranteed to be accurate and up to date.
            </p>
          </Part>
          <Part title="Links">
            <p>
              Our own content is to be distinguished from cross-references (“links”) to websites of
              other providers. These links only provide access for using third-party content. Prior
              to providing links to other websites, we review third-party content for potential
              civil or criminal liability. However, a continuous review of third-party content for
              changes is not possible, and therefore we cannot accept any responsibility. For
              illegal, incorrect, or incomplete content, including any damage arising from the use
              or non-use of third-party information, liability rests solely with the provider of the
              website.
            </p>
          </Part>
        </article>
      </div>
    </Page>
  );
}

/** The privacy policy (Datenschutzerklärung), reachable without signing in. */
export function PrivacyPolicyPage() {
  return (
    <Page title="Privacy policy" narrow>
      <div className="stack legal-text">
        <p lang="de">
          Die deutschsprachige Fassung dieser Datenschutzerklärung ist rechtsverbindlich. Die
          englische Übersetzung dient lediglich der Information.
        </p>
        <p>
          The German version of this privacy policy is legally binding. The English translation is
          provided for informational purposes only.
        </p>
        <LanguageLinks german="datenschutz" english="privacy-en" />
        <PrivacyGerman />
        <PrivacyEnglish />
      </div>
    </Page>
  );
}

function PrivacyGerman() {
  return (
    <article lang="de" id="datenschutz" className="stack">
      <h2>Datenschutzerklärung</h2>

      <Part title="1. Verantwortlicher">
        <p>
          Verantwortlich für die Datenverarbeitung im Sinne der Datenschutz-Grundverordnung (DSGVO)
          ist:
        </p>
        <Lines>
          {[
            'Technische Universität München',
            'Research Group for Applied Education Technologies (AET)',
            'Verantwortliche Person: Prof. Dr. Stephan Krusche',
            'Boltzmannstr. 3',
            '85748 Garching b. München',
            <>
              E-Mail: <Mailbox />
            </>,
            <>
              Website: <a href="https://aet.cit.tum.de">https://aet.cit.tum.de</a>
            </>,
          ]}
        </Lines>
        <p>
          Die Technische Universität München ist eine Körperschaft des öffentlichen Rechts und
          zugleich staatliche Einrichtung (Art. 4 Abs. 1 BayHIG). Sie wird gesetzlich vertreten
          durch den Präsidenten.
        </p>
      </Part>

      <Part title="2. Datenschutzbeauftragter">
        <p>Der Datenschutzbeauftragte der Technischen Universität München ist:</p>
        <Lines>
          {[
            'Dr. Fabian Franzen',
            'Datenschutzbüro',
            'Boltzmannstr. 3, 85748 Garching',
            'Telefon: +49 89 289-17052',
            'E-Mail: datenschutz(at)tum.de',
            <>
              Website: <a href="https://www.datenschutz.tum.de">www.datenschutz.tum.de</a>
            </>,
          ]}
        </Lines>
      </Part>

      <Part title="3. Allgemeines zur Datenverarbeitung">
        <p>
          Lanyard ist eine Webanwendung der Research Group for Applied Education Technologies (AET).
          Studierende und Beschäftigte der TUM beantragen darüber befristeten Zugang zu Projekten in
          den GitHub-Organisationen der AET. Die Maintainer eines Projekts entscheiden über die
          Anträge. Lanyard nimmt bewilligte Personen in die passenden Teams auf GitHub auf, entfernt
          sie nach Ablauf des Zugangs wieder und gleicht die Mitglieder der Organisationen
          regelmäßig mit den erteilten Zugängen ab.
        </p>
        <p>
          Wir verarbeiten personenbezogene Daten im Einklang mit der Datenschutz-Grundverordnung
          (DSGVO), dem Bayerischen Datenschutzgesetz (BayDSG), dem Bayerischen
          Hochschulinnovationsgesetz (BayHIG) und dem
          Telekommunikation-Digitale-Dienste-Datenschutz-Gesetz (TDDDG).
        </p>
      </Part>

      <Part title="4. Rechtsgrundlagen der Verarbeitung">
        <p>
          <strong>
            Art. 6 Abs. 1 lit. e DSGVO i.V.m. Art. 4 Abs. 1 BayDSG und Art. 2 Abs. 1 BayHIG:
          </strong>{' '}
          Wahrnehmung einer Aufgabe, die im öffentlichen Interesse liegt oder in Ausübung
          öffentlicher Gewalt erfolgt. Die Technische Universität München nimmt als Hochschule in
          öffentlicher Trägerschaft Aufgaben in Lehre und Forschung wahr. Die Verarbeitung in
          Lanyard ist erforderlich, um den Zugang zu den Softwareprojekten der AET, die in Lehre und
          Forschung genutzt werden, zu vergeben, zu befristen und abzusichern. Alle in dieser
          Erklärung beschriebenen Verarbeitungen beruhen auf dieser Rechtsgrundlage.
        </p>
      </Part>

      <Part title="5. Kategorien personenbezogener Daten">
        <p>
          Im Folgenden informieren wir Sie über die einzelnen Kategorien personenbezogener Daten,
          die wir verarbeiten, den jeweiligen Zweck und die Rechtsgrundlage.
        </p>
        <h4>5.1 TUM-Konto und Anmeldung</h4>
        <p>
          Zweck: Anmeldung, Identifizierung der Nutzerinnen und Nutzer und Vergabe der Admin-Rolle.
          <br />
          Rechtsgrundlage: Art. 6 Abs. 1 lit. e DSGVO
        </p>
        <ul>
          <li>TUM-Kennung, Name und E-Mail-Adresse</li>
          <li>interne Kennung des Anmeldedienstes</li>
          <li>Zeitpunkt der letzten Anmeldung und Admin-Rolle</li>
          <li>Zeitpunkt, zu dem Sie Ihr GitHub-Profilbild bestätigt haben</li>
          <li>Zeitpunkt, zu dem ein Admin Ihre Zugänge gesammelt beendet hat (Offboarding)</li>
        </ul>
        <p>
          Hinweis: TUM-Kennung, Name, E-Mail-Adresse und Admin-Rolle erhalten wir bei der Anmeldung
          aus Ihrem TUM-Konto über den Anmeldedienst (Keycloak) der AET.
        </p>

        <h4>5.2 GitHub-Verknüpfung</h4>
        <p>
          Zweck: Zuordnung Ihres TUM-Kontos zu Ihrem GitHub-Konto, damit Lanyard Ihren Zugang auf
          GitHub anlegen kann.
          <br />
          Rechtsgrundlage: Art. 6 Abs. 1 lit. e DSGVO
        </p>
        <ul>
          <li>GitHub-ID und GitHub-Login</li>
          <li>Zeitpunkt der Verknüpfung</li>
        </ul>
        <p>
          Hinweis: Zur Verknüpfung melden Sie sich bei GitHub an. Lanyard nutzt das dabei
          ausgestellte GitHub-Token nur, um Ihre GitHub-ID und Ihren Login abzufragen, widerruft es
          danach und speichert es nicht.
        </p>

        <h4>5.3 Anträge und Zugänge</h4>
        <p>
          Zweck: Beantragung, Entscheidung und Verwaltung befristeter Zugänge zu Projekten.
          <br />
          Rechtsgrundlage: Art. 6 Abs. 1 lit. e DSGVO
        </p>
        <ul>
          <li>Projekt, Rolle, Begründung und Dauer</li>
          <li>
            Zeitpunkte von Antrag und Entscheidung, entscheidende Person, Kommentar bei Ablehnung
          </li>
          <li>Beginn und Ende der Mitgliedschaft</li>
          <li>Zeitpunkt der Annahme des Verhaltenskodex</li>
          <li>Erinnerungen vor Ablauf eines Zugangs</li>
        </ul>
        <p>
          Hinweis: Die Maintainer eines Projekts sehen bei der Prüfung Ihres Antrags Ihren Namen,
          Ihre TUM-Kennung, Ihren GitHub-Login und Ihr GitHub-Profilbild.
        </p>

        <h4>5.4 Änderungen auf GitHub</h4>
        <p>
          Zweck: Zugänge auf GitHub anlegen und entfernen.
          <br />
          Rechtsgrundlage: Art. 6 Abs. 1 lit. e DSGVO
        </p>
        <ul>
          <li>
            GitHub-ID und GitHub-Login der Person, deren Zugang hinzugefügt oder entfernt wird, mit
            Team, Organisation und Ergebnis des Auftrags
          </li>
        </ul>

        <h4>5.5 Abgleich der GitHub-Organisationen</h4>
        <p>
          Zweck: Sicherstellen, dass nur Personen mit gültigem Zugang Mitglied der
          GitHub-Organisationen der AET sind, und Erkennen der Owner einer Organisation, die diese
          in Lanyard verwalten dürfen.
          <br />
          Rechtsgrundlage: Art. 6 Abs. 1 lit. e DSGVO
        </p>
        <ul>
          <li>GitHub-IDs und Logins der Mitglieder, Collaborators und Owner der Organisationen</li>
          <li>Ereignisse, die GitHub an Lanyard meldet (Webhooks), mit GitHub-ID und Login</li>
          <li>
            Ausnahmen für Personen, die ihren Zugang ohne Lanyard behalten: GitHub-ID, Name, Grund,
            Ende der Ausnahme und anlegende Person
          </li>
        </ul>
        <p>
          Hinweis: Diese Daten betreffen auch Personen ohne Lanyard-Konto, etwa externe Mitwirkende.
          Wir erhalten sie nicht von Ihnen, sondern von GitHub.
        </p>

        <h4>5.6 E-Mail-Benachrichtigungen</h4>
        <p>
          Zweck: Information über Anträge, Entscheidungen, den Ablauf von Zugängen und
          fehlgeschlagene Änderungen auf GitHub.
          <br />
          Rechtsgrundlage: Art. 6 Abs. 1 lit. e DSGVO
        </p>
        <ul>
          <li>Name und E-Mail-Adresse der Empfänger, Betreff und Text der E-Mails</li>
          <li>abbestellte Benachrichtigungsarten</li>
          <li>Empfänger von Fehlerberichten</li>
          <li>Hinweise an Admins, die einen GitHub-Login nennen können</li>
        </ul>
        <p>
          Der Versand erfolgt über einen Mailserver des Leibniz-Rechenzentrums (LRZ), siehe
          Abschnitt 6.2.
        </p>

        <h4>5.7 Audit-Log</h4>
        <p>
          Zweck: Nachvollziehbarkeit aller Änderungen an Zugängen, Projekten und Organisationen.
          <br />
          Rechtsgrundlage: Art. 6 Abs. 1 lit. e DSGVO
        </p>
        <ul>
          <li>wer wann was für wen geändert hat</li>
        </ul>

        <h4>5.8 Serverprotokolle und Datensicherung</h4>
        <p>
          Zweck: Betrieb, Fehleranalyse und Schutz der Plattform vor Angriffen sowie
          Wiederherstellung nach einem Ausfall.
          <br />
          Rechtsgrundlage: Art. 6 Abs. 1 lit. e DSGVO
        </p>
        <ul>
          <li>
            Reverse-Proxy: IP-Adresse, Datum und Uhrzeit, aufgerufene Adresse, HTTP-Statuscode,
            Datenmenge sowie Referrer und Browserkennung (sofern übermittelt)
          </li>
          <li>
            Anwendungsserver: interne IDs; bei abgelehnten Anfragen (fehlgeschlagene Anmeldung,
            ungültige Sitzung, ungültige Signatur eines Webhooks) zusätzlich die IP-Adresse
          </li>
          <li>Datensicherung: nächtliche verschlüsselte Kopie der Datenbank</li>
        </ul>
        <p>
          Hinweis: Die Protokolle werden im zentralen Protokollsystem der AET gespeichert und nur
          bei Störungen oder Sicherheitsvorfällen ausgewertet. Sie werden nicht mit anderen Daten
          zusammengeführt und nicht zur Bewertung von Personen verwendet. Die Datensicherung wird
          nur zur Wiederherstellung genutzt.
        </p>
      </Part>

      <Part title="6. Empfänger und Übermittlung an Drittländer">
        <p>
          Ihre personenbezogenen Daten werden grundsätzlich innerhalb der Technischen Universität
          München verarbeitet. Eine Übermittlung an Dritte oder in Drittländer findet nur in den
          nachfolgend beschriebenen Fällen statt:
        </p>
        <h4>6.1 GitHub (GitHub, Inc., USA)</h4>
        <p>
          Lanyard verwaltet Zugänge zu Organisationen auf GitHub, einem Dienst der GitHub, Inc., 88
          Colin P. Kelly Jr. Street, San Francisco, CA 94107, USA. Wenn Sie in ein Team aufgenommen
          oder daraus entfernt werden, übermittelt Lanyard Ihre GitHub-ID und Ihren GitHub-Login an
          GitHub; GitHub erfährt dadurch, welchem Projekt Sie angehören. Zur Verknüpfung Ihres
          Kontos melden Sie sich direkt bei GitHub an. Profilbilder lädt Ihr Browser direkt von
          GitHub (avatars.githubusercontent.com); dabei erhält GitHub Ihre IP-Adresse.
        </p>
        <p>
          Die Übermittlung erfolgt auf Grundlage von Art. 6 Abs. 1 lit. e DSGVO. GitHub, Inc. nimmt
          am EU-U.S. Data Privacy Framework teil. Weitere Informationen finden Sie unter:{' '}
          <a href="https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement">
            GitHub General Privacy Statement
          </a>
        </p>
        <h4>6.2 Leibniz-Rechenzentrum (LRZ, Garching)</h4>
        <p>
          E-Mails versendet Lanyard über den Mailserver des Leibniz-Rechenzentrums der Bayerischen
          Akademie der Wissenschaften, Boltzmannstr. 1, 85748 Garching. Dabei werden Name und
          E-Mail-Adresse der Empfänger sowie Betreff und Text der E-Mail an das LRZ übermittelt. Die
          Übermittlung erfolgt auf Grundlage von Art. 6 Abs. 1 lit. e DSGVO.
        </p>
      </Part>

      <Part title="7. Speicherdauer">
        <p>
          Personenbezogene Daten werden nur so lange gespeichert, wie dies zur Erfüllung des
          jeweiligen Verarbeitungszwecks erforderlich ist oder gesetzliche Aufbewahrungsfristen dies
          vorschreiben.
        </p>
        <ul>
          <li>
            <strong>Konto und Zugänge</strong> (TUM-Konto, GitHub-Verknüpfung, Anträge, Zugänge,
            Verhaltenskodex, E-Mail-Einstellungen, Änderungen auf GitHub und Audit-Log-Einträge über
            Sie): Löschung ein Jahr nach Ende Ihres letzten Zugangs bzw. nach der letzten
            Entscheidung über einen Antrag, wenn Sie sich seitdem nicht angemeldet haben und kein
            Antrag oder Zugang mehr offen ist.
          </li>
          <li>
            <strong>Audit-Log-Einträge, in denen Sie für andere gehandelt haben:</strong> bleiben
            nach der Löschung Ihres Kontos erhalten, aber ohne Bezug zu Ihrer Person.
          </li>
          <li>
            <strong>
              Versandte E-Mails, Empfänger von Fehlerberichten und Hinweise an Admins:
            </strong>{' '}
            30 Tage nach dem Versand.
          </li>
          <li>
            <strong>Inhalte von GitHub-Webhooks:</strong> 7 Tage.
          </li>
          <li>
            <strong>Abgleich der GitHub-Organisationen:</strong> 90 Tage; der jeweils letzte
            Abgleich ohne Änderungen einer Organisation bleibt bis zum nächsten erhalten.
          </li>
          <li>
            <strong>Owner einer GitHub-Organisation:</strong> solange die Person Owner ist.
          </li>
          <li>
            <strong>Ausnahmen:</strong> ein Jahr nach ihrem Ende.
          </li>
          <li>
            <strong>
              Audit-Log-Einträge, die eine Person ohne Lanyard-Konto mit GitHub-ID, Login oder Namen
              nennen:
            </strong>{' '}
            ein Jahr nach dem Eintrag werden diese Angaben und der Grund einer Ausnahme entfernt;
            der Eintrag bleibt ohne Bezug zur Person erhalten.
          </li>
          <li>
            <strong>Cookies:</strong> siehe Abschnitt 8.
          </li>
          <li>
            <strong>Serverprotokolle:</strong> 90 Tage.
          </li>
          <li>
            <strong>Datensicherungen:</strong> bis zu 13 Monate; danach werden sie überschrieben.
          </li>
        </ul>
      </Part>

      <Part title="8. Lokale Speicherung im Browser (§ 25 TDDDG)">
        <ul>
          <li>
            Anmeldung: Zugangs- und Erneuerungstoken Ihrer Sitzung (__Host-lanyard_at,
            __Host-lanyard_rt) und ein Schutz gegen gefälschte Anfragen (__Host-lanyard_csrf). Sie
            werden bei der Abmeldung gelöscht und gelten höchstens 8 Stunden nach der letzten
            Anmeldung oder Erneuerung, das Zugangstoken zusätzlich für seine eigene
            Gültigkeitsdauer.
          </li>
          <li>
            Anmeldung und GitHub-Verknüpfung: ein Prüfwert für die Weiterleitung
            (__Host-lanyard_login, __Host-lanyard_gh_link), 10 Minuten.
          </li>
          <li>
            Ihre Wahl zwischen hellem und dunklem Design (lanyard-theme im lokalen Speicher des
            Browsers), bis Sie sie ändern oder die Browserdaten löschen.
          </li>
        </ul>
        <p>
          Diese Speicherung ist technisch unbedingt erforderlich, um den von Ihnen ausdrücklich
          gewünschten Dienst (Anmeldung und Nutzung der Plattform) zu erbringen, und ist daher gemäß
          § 25 Abs. 2 Nr. 2 TDDDG ohne Einwilligung zulässig. Es werden keine Cookies zu Tracking-
          oder Marketingzwecken eingesetzt.
        </p>
      </Part>

      <Part title="9. Automatisierte Verarbeitung und Entscheidungsfindung">
        <p>
          Es findet keine automatisierte Entscheidungsfindung im Sinne von Art. 22 DSGVO statt, die
          Ihnen gegenüber rechtliche Wirkung entfaltet oder Sie in ähnlicher Weise erheblich
          beeinträchtigt. Über Anträge entscheiden immer die Maintainer eines Projekts oder Admins.
          Lanyard beendet Zugänge automatisch zu dem bei der Entscheidung festgelegten Enddatum und
          entfernt, je nach Einstellung der Organisation, Personen ohne gültigen Zugang von GitHub.
          Dabei setzt Lanyard nur die zuvor von Menschen getroffenen Entscheidungen und Regeln um.
        </p>
      </Part>

      <Part title="10. Pflicht zur Bereitstellung personenbezogener Daten">
        <p>
          Sie sind nicht verpflichtet, Lanyard zu nutzen. Für einen Zugang zu einem Projekt
          benötigen wir jedoch Ihre Anmeldung mit dem TUM-Konto, die Verknüpfung mit Ihrem
          GitHub-Konto, die Annahme des Verhaltenskodex und eine Begründung Ihres Antrags. Ohne
          diese Angaben können wir Ihnen keinen Zugang gewähren. TUM-Kennung, Name und
          E-Mail-Adresse übernehmen wir automatisch aus Ihrem TUM-Konto.
        </p>
      </Part>

      <Part title="11. Ihre Rechte als betroffene Person">
        <p>Sie haben das Recht:</p>
        <ul>
          <li>Auskunft über Ihre gespeicherten Daten zu erhalten (Art. 15 DSGVO),</li>
          <li>unrichtige Daten berichtigen zu lassen (Art. 16 DSGVO),</li>
          <li>die Löschung Ihrer Daten zu verlangen (Art. 17 DSGVO),</li>
          <li>die Einschränkung der Verarbeitung zu verlangen (Art. 18 DSGVO),</li>
          <li>Ihre Daten in einem übertragbaren Format zu erhalten (Art. 20 DSGVO),</li>
          <li>
            der Verarbeitung zu widersprechen (Art. 21 DSGVO), sofern die Verarbeitung auf Art. 6
            Abs. 1 lit. e oder f DSGVO beruht.
          </li>
        </ul>
        <p>
          Zur Ausübung Ihrer Rechte können Sie sich jederzeit an uns wenden: <Mailbox />
        </p>
      </Part>

      <Part title="12. Beschwerderecht bei der Aufsichtsbehörde">
        <p>
          Sie haben das Recht, sich bei der Aufsichtsbehörde zu beschweren, wenn Sie der Ansicht
          sind, dass die Verarbeitung Ihrer Daten gegen Datenschutzrecht verstößt:
        </p>
        <Lines>
          {[
            'Bayerischer Landesbeauftragter für den Datenschutz (BayLfD)',
            'Wagmüllerstr. 18',
            '80538 München',
            'Telefon: +49 89 212672-0',
            <>
              Website: <a href="https://www.datenschutz-bayern.de">www.datenschutz-bayern.de</a>
            </>,
          ]}
        </Lines>
      </Part>

      <Part title="13. SSL/TLS-Verschlüsselung">
        <p>
          Diese Plattform nutzt aus Sicherheitsgründen eine SSL/TLS-Verschlüsselung. Dadurch können
          Daten, die Sie an uns übermitteln, nicht von Dritten mitgelesen werden. Sie erkennen eine
          verschlüsselte Verbindung an der „https://“-Adresszeile und dem Schlosssymbol in Ihrem
          Browser.
        </p>
      </Part>

      <Part title="14. Änderungen dieser Datenschutzerklärung">
        <p>
          Wir behalten uns vor, diese Datenschutzerklärung bei Bedarf anzupassen, um sie an
          geänderte Rechtslagen oder bei Änderungen der Plattform anzupassen. Es gilt jeweils die
          aktuelle, auf dieser Seite veröffentlichte Fassung.
        </p>
        <p>Stand: Dezember 2026</p>
      </Part>
    </article>
  );
}

function PrivacyEnglish() {
  return (
    <article id="privacy-en" className="stack">
      <h2>Privacy policy (English translation)</h2>

      <Part title="1. Controller">
        <p>
          The controller within the meaning of the General Data Protection Regulation (GDPR) is:
        </p>
        <Lines>
          {[
            'Technical University of Munich',
            'Research Group for Applied Education Technologies (AET)',
            'Responsible person: Prof. Dr. Stephan Krusche',
            'Boltzmannstr. 3',
            '85748 Garching b. München, Germany',
            <>
              Email: <Mailbox />
            </>,
            <>
              Website: <a href="https://aet.cit.tum.de">https://aet.cit.tum.de</a>
            </>,
          ]}
        </Lines>
        <p>
          The Technical University of Munich is a public body corporate and a state institution
          (Art. 4(1) BayHIG). It is legally represented by its President.
        </p>
      </Part>

      <Part title="2. Data Protection Officer">
        <p>The Data Protection Officer of the Technical University of Munich is:</p>
        <Lines>
          {[
            'Dr. Fabian Franzen',
            'Datenschutzbüro',
            'Boltzmannstr. 3, 85748 Garching, Germany',
            'Telephone: +49 89 289-17052',
            'Email: datenschutz(at)tum.de',
            <>
              Website: <a href="https://www.datenschutz.tum.de">www.datenschutz.tum.de</a>
            </>,
          ]}
        </Lines>
      </Part>

      <Part title="3. General information on data processing">
        <p>
          Lanyard is a web application of the Research Group for Applied Education Technologies
          (AET). Students and staff of TUM use it to request time-limited access to projects in the
          GitHub organizations of the AET. The maintainers of a project decide on the requests.
          Lanyard adds approved people to the matching teams on GitHub, removes them when their
          access ends, and regularly compares the members of the organizations with the granted
          access.
        </p>
        <p>
          We process personal data in accordance with the General Data Protection Regulation (GDPR),
          the Bavarian Data Protection Act (BayDSG), the Bavarian Higher Education Innovation Act
          (BayHIG) and the Telecommunications Digital Services Data Protection Act (TDDDG).
        </p>
      </Part>

      <Part title="4. Legal basis for processing">
        <p>
          <strong>
            Art. 6(1)(e) GDPR in conjunction with Art. 4(1) BayDSG and Art. 2(1) BayHIG:
          </strong>{' '}
          performance of a task carried out in the public interest or in the exercise of official
          authority. As a publicly funded university, the Technical University of Munich carries out
          tasks in teaching and research. The processing in Lanyard is necessary to grant, limit and
          secure access to the software projects of the AET that are used in teaching and research.
          All processing described in this policy is based on this legal basis.
        </p>
      </Part>

      <Part title="5. Categories of personal data">
        <p>
          Below we inform you about the individual categories of personal data we process, the
          purpose and the legal basis.
        </p>
        <h4>5.1 TUM account and sign-in</h4>
        <p>
          Purpose: sign-in, identification of users and assignment of the admin role.
          <br />
          Legal basis: Art. 6(1)(e) GDPR
        </p>
        <ul>
          <li>TUM ID, name and email address</li>
          <li>internal identifier of the sign-in service</li>
          <li>time of the last sign-in and admin role</li>
          <li>time at which you confirmed your GitHub profile picture</li>
          <li>time at which an admin ended all your access at once (offboarding)</li>
        </ul>
        <p>
          Note: we receive your TUM ID, name, email address and admin role from your TUM account at
          sign-in, through the sign-in service (Keycloak) of the AET.
        </p>

        <h4>5.2 GitHub link</h4>
        <p>
          Purpose: linking your TUM account to your GitHub account, so that Lanyard can set up your
          access on GitHub.
          <br />
          Legal basis: Art. 6(1)(e) GDPR
        </p>
        <ul>
          <li>GitHub ID and GitHub login</li>
          <li>time of the link</li>
        </ul>
        <p>
          Note: to link your account, you sign in to GitHub. Lanyard uses the GitHub token issued
          for this only to look up your GitHub ID and login, revokes it afterwards and does not
          store it.
        </p>

        <h4>5.3 Requests and access</h4>
        <p>
          Purpose: requesting, deciding on and managing time-limited access to projects.
          <br />
          Legal basis: Art. 6(1)(e) GDPR
        </p>
        <ul>
          <li>project, role, reason and duration</li>
          <li>times of request and decision, deciding person, comment on a rejection</li>
          <li>start and end of the membership</li>
          <li>time at which you accepted the code of conduct</li>
          <li>reminders before access ends</li>
        </ul>
        <p>
          Note: when reviewing your request, the maintainers of a project see your name, TUM ID,
          GitHub login and GitHub profile picture.
        </p>

        <h4>5.4 Changes on GitHub</h4>
        <p>
          Purpose: adding and removing access on GitHub.
          <br />
          Legal basis: Art. 6(1)(e) GDPR
        </p>
        <ul>
          <li>
            GitHub ID and GitHub login of the person whose access is added or removed, with team,
            organization and result of the change
          </li>
        </ul>

        <h4>5.5 Review of the GitHub organizations</h4>
        <p>
          Purpose: making sure that only people with valid access are members of the GitHub
          organizations of the AET, and recognizing the owners of an organization, who may manage it
          in Lanyard.
          <br />
          Legal basis: Art. 6(1)(e) GDPR
        </p>
        <ul>
          <li>
            GitHub IDs and logins of the members, collaborators and owners of the organizations
          </li>
          <li>events that GitHub reports to Lanyard (webhooks), with GitHub ID and login</li>
          <li>
            exemptions for people who keep their access outside Lanyard: GitHub ID, name, reason,
            end of the exemption and the person who created it
          </li>
        </ul>
        <p>
          Note: this data also concerns people without a Lanyard account, such as external
          contributors. We receive it from GitHub, not from you.
        </p>

        <h4>5.6 Email notifications</h4>
        <p>
          Purpose: informing about requests, decisions, the end of access and failed changes on
          GitHub.
          <br />
          Legal basis: Art. 6(1)(e) GDPR
        </p>
        <ul>
          <li>name and email address of the recipients, subject and text of the emails</li>
          <li>notification types you unsubscribed from</li>
          <li>recipients of failure reports</li>
          <li>notices to admins, which can name a GitHub login</li>
        </ul>
        <p>
          Emails are sent through a mail server of the Leibniz Supercomputing Centre (LRZ), see
          section 6.2.
        </p>

        <h4>5.7 Audit log</h4>
        <p>
          Purpose: traceability of all changes to access, projects and organizations.
          <br />
          Legal basis: Art. 6(1)(e) GDPR
        </p>
        <ul>
          <li>who changed what for whom, and when</li>
        </ul>

        <h4>5.8 Server logs and backups</h4>
        <p>
          Purpose: operation, troubleshooting and protection of the platform against attacks, and
          recovery after a failure.
          <br />
          Legal basis: Art. 6(1)(e) GDPR
        </p>
        <ul>
          <li>
            Reverse proxy: IP address, date and time, requested address, HTTP status code, amount of
            data, and referrer and browser identification (if transmitted)
          </li>
          <li>
            Application server: internal IDs; for rejected requests (failed sign-in, invalid
            session, invalid webhook signature) also the IP address
          </li>
          <li>Backup: nightly encrypted copy of the database</li>
        </ul>
        <p>
          Note: the logs are stored in the central logging system of the AET and are only analysed
          in case of malfunctions or security incidents. They are not combined with other data and
          are not used to assess people. The backup is used only for recovery.
        </p>
      </Part>

      <Part title="6. Recipients and transfer to third countries">
        <p>
          Your personal data is generally processed within the Technical University of Munich. Data
          is only transferred to third parties or third countries in the cases described below:
        </p>
        <h4>6.1 GitHub (GitHub, Inc., USA)</h4>
        <p>
          Lanyard manages access to organizations on GitHub, a service of GitHub, Inc., 88 Colin P.
          Kelly Jr. Street, San Francisco, CA 94107, USA. When you are added to or removed from a
          team, Lanyard sends your GitHub ID and GitHub login to GitHub; GitHub thereby learns which
          project you belong to. To link your account, you sign in to GitHub directly. Your browser
          loads profile pictures directly from GitHub (avatars.githubusercontent.com), which gives
          GitHub your IP address.
        </p>
        <p>
          The transfer is based on Art. 6(1)(e) GDPR. GitHub, Inc. participates in the EU-U.S. Data
          Privacy Framework. Further information:{' '}
          <a href="https://docs.github.com/site-policy/privacy-policies/github-general-privacy-statement">
            GitHub General Privacy Statement
          </a>
        </p>
        <h4>6.2 Leibniz Supercomputing Centre (LRZ, Garching)</h4>
        <p>
          Lanyard sends emails through the mail server of the Leibniz Supercomputing Centre of the
          Bavarian Academy of Sciences and Humanities, Boltzmannstr. 1, 85748 Garching, Germany. The
          name and email address of the recipients and the subject and text of the email are
          transferred to the LRZ. The transfer is based on Art. 6(1)(e) GDPR.
        </p>
      </Part>

      <Part title="7. Storage period">
        <p>
          Personal data is only stored for as long as necessary to fulfil the respective purpose or
          as required by statutory retention periods.
        </p>
        <ul>
          <li>
            <strong>Account and access</strong> (TUM account, GitHub link, requests, access, code of
            conduct, email settings, changes on GitHub and audit log entries about you): deleted one
            year after your last access ended or the last request was decided, if you have not
            signed in since and no request or access is still open.
          </li>
          <li>
            <strong>Audit log entries in which you acted for others:</strong> kept after your
            account is deleted, but without any reference to you.
          </li>
          <li>
            <strong>Sent emails, recipients of failure reports and notices to admins:</strong> 30
            days after sending.
          </li>
          <li>
            <strong>Contents of GitHub webhooks:</strong> 7 days.
          </li>
          <li>
            <strong>Review of the GitHub organizations:</strong> 90 days; the latest review of an
            organization without changes is kept until the next one.
          </li>
          <li>
            <strong>Owners of a GitHub organization:</strong> as long as the person is an owner.
          </li>
          <li>
            <strong>Exemptions:</strong> one year after they ended.
          </li>
          <li>
            <strong>
              Audit log entries that name a person without a Lanyard account by GitHub ID, login or
              name:
            </strong>{' '}
            one year after the entry, this information and the reason of an exemption are removed;
            the entry is kept without any reference to the person.
          </li>
          <li>
            <strong>Cookies:</strong> see section 8.
          </li>
          <li>
            <strong>Server logs:</strong> 90 days.
          </li>
          <li>
            <strong>Backups:</strong> up to 13 months; they are then overwritten.
          </li>
        </ul>
      </Part>

      <Part title="8. Local storage in the browser (Section 25 TDDDG)">
        <ul>
          <li>
            Sign-in: the access and refresh token of your session (__Host-lanyard_at,
            __Host-lanyard_rt) and a protection against forged requests (__Host-lanyard_csrf). They
            are deleted when you sign out and last at most 8 hours after the last sign-in or
            refresh, the access token additionally for its own validity period.
          </li>
          <li>
            Sign-in and GitHub link: a check value for the redirect (__Host-lanyard_login,
            __Host-lanyard_gh_link), 10 minutes.
          </li>
          <li>
            Your choice between light and dark theme (lanyard-theme in the browser's local storage),
            until you change it or clear your browser data.
          </li>
        </ul>
        <p>
          This storage is strictly necessary to provide the service you explicitly requested
          (sign-in and use of the platform) and is therefore permitted without consent under Section
          25(2)(2) TDDDG. No cookies are used for tracking or marketing purposes.
        </p>
      </Part>

      <Part title="9. Automated processing and decision-making">
        <p>
          There is no automated decision-making within the meaning of Art. 22 GDPR that produces
          legal effects concerning you or similarly significantly affects you. Requests are always
          decided by the maintainers of a project or by admins. Lanyard ends access automatically on
          the end date set in the decision and, depending on the settings of the organization,
          removes people without valid access from GitHub. In doing so, Lanyard only carries out
          decisions and rules made by people beforehand.
        </p>
      </Part>

      <Part title="10. Obligation to provide personal data">
        <p>
          You are not obliged to use Lanyard. For access to a project, however, we need your sign-in
          with your TUM account, the link to your GitHub account, your acceptance of the code of
          conduct and a reason for your request. Without this information we cannot grant you
          access. We take your TUM ID, name and email address automatically from your TUM account.
        </p>
      </Part>

      <Part title="11. Your rights as a data subject">
        <p>You have the right:</p>
        <ul>
          <li>of access to your stored data (Art. 15 GDPR),</li>
          <li>to rectification of inaccurate data (Art. 16 GDPR),</li>
          <li>to erasure of your data (Art. 17 GDPR),</li>
          <li>to restriction of processing (Art. 18 GDPR),</li>
          <li>to data portability (Art. 20 GDPR),</li>
          <li>
            to object to the processing (Art. 21 GDPR), where the processing is based on Art.
            6(1)(e) or (f) GDPR.
          </li>
        </ul>
        <p>
          To exercise your rights, you can contact us at any time: <Mailbox />
        </p>
      </Part>

      <Part title="12. Right to lodge a complaint with the supervisory authority">
        <p>
          You have the right to lodge a complaint with the supervisory authority if you believe that
          the processing of your data violates data protection law:
        </p>
        <Lines>
          {[
            'Bayerischer Landesbeauftragter für den Datenschutz (BayLfD)',
            'Wagmüllerstr. 18',
            '80538 München, Germany',
            'Telephone: +49 89 212672-0',
            <>
              Website: <a href="https://www.datenschutz-bayern.de">www.datenschutz-bayern.de</a>
            </>,
          ]}
        </Lines>
      </Part>

      <Part title="13. SSL/TLS encryption">
        <p>
          For security reasons, this platform uses SSL/TLS encryption. This means that data you
          transmit to us cannot be read by third parties. You can recognize an encrypted connection
          by the “https://” in the address bar and the lock symbol in your browser.
        </p>
      </Part>

      <Part title="14. Changes to this privacy policy">
        <p>
          We reserve the right to adapt this privacy policy if necessary, to reflect changes in the
          legal situation or changes to the platform. The current version published on this page
          applies.
        </p>
        <p>Last updated: December 2026</p>
      </Part>
    </article>
  );
}
