import { Page } from '../common';

// Issue #25: the privacy policy still needs the responsible TUM contact's review. Until then it says so.

/** The legal notice (Impressum), reachable without signing in. */
export function LegalNoticePage() {
  return (
    <Page title="Legal notice" narrow>
      <div className="stack legal-text">
        <section>
          <h2>Publisher</h2>
          <p>
            Technical University of Munich
            <br />
            Postal address: Arcisstrasse 21, 80333 Munich
            <br />
            Telephone: +49-(0)89-289-01
            <br />
            Fax: +49-(0)89-289-22000
            <br />
            Email: poststelle(at)tum.de
          </p>
        </section>
        <section>
          <h2>Authorized to represent</h2>
          <p>
            The Technical University of Munich is legally represented by the President Prof. Dr.
            Thomas F. Hofmann.
          </p>
        </section>
        <section>
          <h2>VAT identification number</h2>
          <p>DE811193231 (in accordance with § 27a of the German VAT tax act - UStG)</p>
        </section>
        <section>
          <h2>Responsible for content</h2>
          <p>
            Prof. Dr. Stephan Krusche
            <br />
            Boltzmannstrasse 3
            <br />
            85748 Garching
          </p>
        </section>
        <section>
          <h2>Terms of use</h2>
          <p>
            Texts, images, graphics as well as the design of these Internet pages may be subject to
            copyright. The following are not protected by copyright according to §5 of copyright law
            (Urheberrechtsgesetz (UrhG)).
          </p>
          <p>
            Laws, ordinances, official decrees and announcements as well as decisions and officially
            written guidelines for decisions and other official works that have been published in
            the official interest for general knowledge, with the restriction that the provisions on
            prohibition of modification and indication of source in Section 62 (1) to (3) and
            Section 63 (1) and (2) UrhG apply accordingly.
          </p>
          <p>
            As a private individual, you may use copyrighted material for private and other personal
            use within the scope of Section 53 UrhG. Any duplication or use of objects such as
            images, diagrams, sounds or texts in other electronic or printed publications is not
            permitted without our agreement. This consent will be granted upon request by the person
            responsible for the content. The reprinting and evaluation of press releases and
            speeches are generally permitted with reference to the source. Furthermore, texts,
            images, graphics and other files may be subject in whole or in part to the copyright of
            third parties. The persons responsible for the content will also provide more detailed
            information on the existence of possible third-party rights.
          </p>
        </section>
        <section>
          <h2>Liability disclaimer</h2>
          <p>
            The information provided on this website has been collected and verified to the best of
            our knowledge and belief. However, there will be no warranty that the information
            provided is up-to-date, correct, complete, and available. There is no contractual
            relationship with users of this website.
          </p>
          <p>
            We accept no liability for any loss or damage caused by using this website. The
            exclusion of liability does not apply where the provisions of the German Civil Code
            (BGB) on liability in case of breach of official duty are applicable (§ 839 of the BGB).
            We accept no liability for any loss or damage caused by malware when accessing or
            downloading data or the installation or use of software from this website.
          </p>
          <p>
            Where necessary in individual cases: the exclusion of liability does not apply to
            information governed by the Directive 2006/123/EC of the European Parliament and of the
            Council. This information is guaranteed to be accurate and up to date.
          </p>
        </section>
        <section>
          <h2>Links</h2>
          <p>
            Our own content is to be distinguished from cross-references (“links”) to websites of
            other providers. These links only provide access for using third-party content in
            accordance with § 8 of the German telemedia act (TMG). Prior to providing links to other
            websites, we review third-party content for potential civil or criminal liability.
            However, a continuous review of third-party content for changes is not possible, and
            therefore we cannot accept any responsibility. For illegal, incorrect, or incomplete
            content, including any damage arising from the use or non-use of third-party
            information, liability rests solely with the provider of the website.
          </p>
        </section>
      </div>
    </Page>
  );
}

/** The privacy policy (Datenschutzerklärung), reachable without signing in. */
export function PrivacyPolicyPage() {
  return (
    <Page title="Privacy policy" narrow>
      <p>TBD</p>
    </Page>
  );
}
