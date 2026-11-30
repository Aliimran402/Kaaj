import { useTranslation } from 'react-i18next';
import { Card, Container, ErrorAlert, PageBanner, Spinner } from '../../components/ui';
import { usePageTitle } from '../../lib/usePageTitle';
import { useSeekerProfile } from '../seeker-profile/api';
import { AddDocumentCard } from './AddDocumentCard';
import { useMyDocuments } from './api';
import { DocumentCard } from './DocumentCard';

/** View: "My licences and certificates": add one, and see each one's check, badge and expiry. */
export function MyDocumentsPage() {
  const { t } = useTranslation();
  usePageTitle(t('documents.title'));
  const documents = useMyDocuments();
  const profile = useSeekerProfile();

  return (
    <>
      <PageBanner title={t('documents.title')} subtitle={t('documents.subtitle')} />
      <Container className="grid gap-6 py-8 sm:py-10 lg:grid-cols-[22rem_minmax(0,1fr)] lg:items-start">
        <div className="lg:sticky lg:top-6">
          <AddDocumentCard hasProfile={profile.data != null} profileLoading={profile.isPending} />
        </div>
        <section aria-labelledby="documents-title" className="space-y-4">
          <h2 id="documents-title" className="text-lg font-bold text-ink">
            {t('documents.list.title')}
          </h2>
          {documents.isPending ? (
            <Spinner />
          ) : documents.isError ? (
            <ErrorAlert error={documents.error} />
          ) : documents.data.length === 0 ? (
            <Card>
              <p className="text-muted">{t('documents.list.empty')}</p>
            </Card>
          ) : (
            <ul className="space-y-4">
              {documents.data.map((document) => (
                <li key={document.id}>
                  <DocumentCard document={document} />
                </li>
              ))}
            </ul>
          )}
        </section>
      </Container>
    </>
  );
}
