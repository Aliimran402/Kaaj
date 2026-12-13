/**
 * Messaging module · feature M3-4: messages and notifications.
 * <p>
 * Chat: when an employer shortlists a job seeker (M2-2), a conversation about that application opens for both. Phone
 * numbers, e-mail addresses and chat-app names are hidden in every message before it is stored
 * ({@link app.kaaj.shared.ScamPatterns}), so people talk through Kaaj and never share numbers there. It stays open while
 * the application is shortlisted, called for an interview or hired; after a decline or a withdrawal it is only readable.
 * <p>
 * Notifications, in the reader's language: a new message; a new applicant or a withdrawal (employers); the employer's
 * decisions (job seekers); new matching jobs, chosen by matching (M3-1, at most 3 a day); a post removed as a scam (its
 * applicants); a document about to expire (M1-1); the verification result (employers, M1-3). They come from other
 * modules' events: {@code ApplicationSubmitted}, {@code ApplicationStatusChanged}, {@code NewMatchesFound},
 * {@code JobRemovedAsScam}, {@code CredentialExpiring}, {@code EmployerVerified}, {@code EmployerRejected}. Applications
 * are read through {@link app.kaaj.application.Hiring}.
 * <p>
 * Real time: an open page keeps one Server-Sent Events stream ({@code GET /api/v1/events}) instead of a WebSocket: the
 * server only needs to push, and sending stays a normal POST with the session and CSRF checks. A new message or
 * notification is pushed on it, and the page reloads what changed. Nothing of this module is used by others.
 * <p>
 * MVC inside {@code internal}: Model = {@code ConversationStore}, {@code NotificationStore}, {@code ChatService},
 * {@code NotificationService}, {@code NotificationListeners}, {@code LiveEvents}; View = {@code MessagingViews};
 * Controller = {@code ConversationController}, {@code NotificationController}, {@code LiveEventsController}.
 */
package app.kaaj.messaging;
