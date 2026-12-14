package app.kaaj.credential.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import app.kaaj.credential.CredentialVerified;
import app.kaaj.credential.DocumentType;
import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.shared.FileStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** The background check with a mocked Gemini ({@link CredentialReader}) and a mocked database. */
class DocumentCheckerTest {
    static final byte[] PHOTO = {1, 2, 3};

    final SeekerDocumentRepository documents = mock(SeekerDocumentRepository.class);
    final FileStore files = mock(FileStore.class);
    final CredentialReader reader = mock(CredentialReader.class);
    final SeekerDirectory seekers = mock(SeekerDirectory.class);
    final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    final DocumentChecker checker = new DocumentChecker(documents, files, reader,
            new CredentialVerifier(new TradeMatcher(Samples.taxonomy())), seekers, events,
            mock(PlatformTransactionManager.class));

    SeekerDocument document;

    @BeforeEach
    void setUp() {
        // The mocked transaction manager runs no real transactions: collect the "after commit" work by hand
        TransactionSynchronizationManager.initSynchronization();
        document = SeekerDocument.upload(UUID.randomUUID(), DocumentType.PRIVATE_TRAINING_CERT, "document-a.jpg", "a.jpg",
                Instant.now());
        when(documents.lockById(document.getId())).thenReturn(Optional.of(document));
        when(files.open("document-a.jpg"))
                .thenReturn(Optional.of(new FileStore.FileContent("document-a.jpg", "image/jpeg", PHOTO)));
        when(seekers.findByOwner(document.getUserId())).thenReturn(Optional.of(profile(document.getUserId(), Samples.RAHIM)));
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    void aClearCertificateIsVerifiedItsBadgeAnnouncedAndItsPhotoDeletedAfterTheCommit() {
        when(reader.read(DocumentType.PRIVATE_TRAINING_CERT, PHOTO, "image/jpeg"))
                .thenReturn(Optional.of(Samples.training(DocumentService.today())));

        checker.check(document.getId());

        assertThat(document.getStatus()).isEqualTo(DocumentStatus.VERIFIED);
        verify(events).publishEvent(any(CredentialVerified.class));
        verify(files, never()).delete(any());
        commit();
        verify(files).delete("document-a.jpg");
    }

    @Test
    void whenGeminiCannotReadItTheDocumentWaitsForAnAdminWithItsPhoto() {
        when(reader.read(any(), any(), any())).thenReturn(Optional.empty());

        checker.check(document.getId());

        assertThat(document.getStatus()).isEqualTo(DocumentStatus.NEEDS_REVIEW);
        assertThat(document.getReasons()).containsExactly(ReasonCode.UNREADABLE);
        assertThat(document.getFileKey()).isEqualTo("document-a.jpg");
        verify(events, never()).publishEvent(any());
        commit();
        verify(files, never()).delete(any());
    }

    @Test
    void aDocumentRetakenDuringTheReadKeepsItsNewPhotoAndTheLateResultIsDropped() {
        when(reader.read(any(), any(), any())).thenAnswer(call -> {
            // While Gemini reads, the person retakes... (here: the document moved on to another photo)
            document.recordCheck(null, CredentialVerifier.Decision.unreadable(), Instant.now());
            document.retake("document-b.jpg", "b.jpg", Instant.now());
            return Optional.of(Samples.training(DocumentService.today()));
        });

        checker.check(document.getId());

        assertThat(document.getStatus()).isEqualTo(DocumentStatus.PENDING);
        assertThat(document.getFileKey()).isEqualTo("document-b.jpg");
        verify(events, never()).publishEvent(any());
    }

    @Test
    void aDocumentBeingCheckedIsNotReadTwice() {
        document.claim(Instant.now(), DocumentChecker.STALE);

        checker.check(document.getId());

        verifyNoInteractions(reader);
        assertThat(document.getStatus()).isEqualTo(DocumentStatus.PENDING);
    }

    @Test
    void theSameCertificateVerifiedOnAnotherAccountNeedsALook() {
        when(reader.read(any(), any(), any())).thenReturn(Optional.of(Samples.training(DocumentService.today())));
        when(documents.existsByStatusAndTypeAndDocNumberAndUserIdNot(eq(DocumentStatus.VERIFIED),
                eq(DocumentType.PRIVATE_TRAINING_CERT), eq(Samples.CERTIFICATE_NUMBER), eq(document.getUserId()))).thenReturn(true);

        checker.check(document.getId());

        assertThat(document.getReasons()).containsExactly(ReasonCode.DUPLICATE);
    }

    private static void commit() {
        List<TransactionSynchronization> work = TransactionSynchronizationManager.getSynchronizations();
        work.forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));
    }

    static SeekerSummary profile(UUID owner, String name) {
        return new SeekerSummary(UUID.randomUUID(), owner, name, false, "driver", List.of(), List.of(), 5, null,
                Set.of(), "Tongi, Gazipur", null, null, null, null, null, null, null, Set.of(), true, 40, Instant.now());
    }
}
