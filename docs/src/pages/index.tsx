import Link from '@docusaurus/Link';
import Layout from '@theme/Layout';
import styles from './index.module.css';

const guides = [
  {
    title: 'Users',
    path: '/user/',
    description: 'Sign in with TUM, link GitHub, and request access to a project.',
  },
  {
    title: 'Maintainers',
    path: '/maintainer/',
    description: 'Review requests, manage intake, and follow up on GitHub failures.',
  },
  {
    title: 'Platform admins',
    path: '/admin/',
    description: 'Install the GitHub App, set up projects, and appoint maintainers.',
  },
];

export default function Home() {
  return (
    <Layout title="User and admin guides" description="Learn how to use and operate Lanyard.">
      <main className={styles.main}>
        <div className="container">
          <header className={styles.intro}>
            <h1>Lanyard documentation</h1>
            <p>Lanyard manages time-limited access to AET GitHub projects.</p>
          </header>
          <nav aria-label="Documentation guides">
            <ul className={styles.guides}>
              {guides.map(({ title, path, description }) => (
                <li className={styles.guide} key={path}>
                  <h2>
                    <Link to={path}>{title}</Link>
                  </h2>
                  <p>{description}</p>
                </li>
              ))}
            </ul>
          </nav>
        </div>
      </main>
    </Layout>
  );
}
