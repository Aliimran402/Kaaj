package app.kaaj.messaging.internal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.application.ApplicationSummary;
import app.kaaj.application.Hiring;
import app.kaaj.employer.EmployerDirectory;
import app.kaaj.employer.EmployerSummary;
import app.kaaj.job.JobDirectory;
import app.kaaj.job.JobSummary;
import app.kaaj.messaging.internal.ConversationStore.Conversation;
import app.kaaj.messaging.internal.ConversationStore.Listed;
import app.kaaj.messaging.internal.ConversationStore.Message;
import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.Cursor;
import app.kaaj.shared.ScamPatterns;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Model: chat between an employer and a job seeker about one application, from the shortlist on. Only the two people
 * in it can read or write (anyone else gets 404). Contacts are hidden before a message is stored.
 */
@Service
@Transactional
class ChatService {
    static final int MAX_LENGTH = 1000;
    static final int PAGE_SIZE = 50;
    /** Messages per person in one minute, then 429: enough to talk, too few to flood. */
    static final int PER_MINUTE = 20;
    /** The application statuses in which the two can write; after "not selected" or a withdrawal it is only readable. */
    static final Set<ApplicationStatus> OPEN_STATUSES = EnumSet.of(ApplicationStatus.SHORTLISTED,
            ApplicationStatus.INTERVIEWED, ApplicationStatus.HIRED);

    /** A conversation with what the reader needs: the post, the other person, whether it is open, the last message. */
    record Thread(Conversation conversation, String jobTitleBn, String jobTitleEn, String otherName, boolean otherIsEmployer,
                  ApplicationStatus status, boolean open, Listed listed) {}

    /** A page of messages, oldest first, and the cursor for older ones. */
    record Messages(List<Message> items, String olderCursor) {}

    private final ConversationStore conversations;
    private final NotificationService notifications;
    private final LiveEvents live;
    private final Hiring hiring;
    private final JobDirectory jobs;
    private final EmployerDirectory employers;
    private final SeekerDirectory seekers;
    private final Map<UUID, List<Instant>> recent = new ConcurrentHashMap<>();

    ChatService(ConversationStore conversations, NotificationService notifications, LiveEvents live,
                Hiring hiring, JobDirectory jobs, EmployerDirectory employers, SeekerDirectory seekers) {
        this.conversations = conversations;
        this.notifications = notifications;
        this.live = live;
        this.hiring = hiring;
        this.jobs = jobs;
        this.employers = employers;
        this.seekers = seekers;
    }

    /**
     * The application's conversation, made now if needed (shortlisting makes it already). Only the employer of the post
     * and the job seeker who applied (anyone else: 404 application.not-found); a new one only from the shortlist on.
     */
    Thread open(UUID userId, boolean asEmployer, UUID applicationId) {
        ApplicationSummary application = asEmployer ? hiring.applicationForEmployer(userId, applicationId)
                : hiring.applicationForSeeker(userId, applicationId);
        Conversation conversation = conversations.findByApplication(applicationId).orElse(null);
        if (conversation == null) {
            if (!OPEN_STATUSES.contains(application.status())) throw ApiException.conflict("chat.not-open");
            UUID employerUserId = asEmployer ? userId : jobs.findById(application.jobId())
                    .flatMap(job -> employers.findById(job.employerId())).map(EmployerSummary::ownerId)
                    .orElseThrow(() -> ApiException.notFound("application.not-found"));
            conversation = conversations.open(applicationId, application.jobId(), employerUserId,
                    application.seekerUserId());
        }
        return thread(userId, conversation, null);
    }

    @Transactional(readOnly = true)
    Thread one(UUID userId, UUID conversationId) {
        return thread(userId, mine(userId, conversationId), null);
    }

    @Transactional(readOnly = true)
    List<Thread> list(UUID userId) {
        List<Thread> threads = new ArrayList<>();
        for (Listed listed : conversations.listFor(userId)) threads.add(thread(userId, listed.conversation(), listed));
        return threads;
    }

    @Transactional(readOnly = true)
    Messages messages(UUID userId, UUID conversationId, String cursor) {
        mine(userId, conversationId);
        Cursor before = cursor == null || cursor.isBlank() ? null : Cursor.decode(cursor);
        List<Message> newestFirst = conversations.messages(conversationId, before == null ? null : before.at(),
                before == null ? null : before.id(), PAGE_SIZE + 1);
        String older = null;
        if (newestFirst.size() > PAGE_SIZE) {
            newestFirst = newestFirst.subList(0, PAGE_SIZE);
            Message oldest = newestFirst.getLast();
            older = new Cursor(oldest.createdAt(), oldest.id()).encode();
        }
        List<Message> oldestFirst = new ArrayList<>(newestFirst);
        Collections.reverse(oldestFirst);
        return new Messages(oldestFirst, older);
    }

    /** Sends a message with phone numbers, e-mail addresses and chat-app names hidden; tells the other person. */
    Message send(UUID userId, UUID conversationId, String text) {
        Conversation conversation = mine(userId, conversationId);
        String body = text == null ? "" : text.strip();
        if (body.isEmpty()) throw ApiException.badRequest("chat.message.empty");
        if (body.length() > MAX_LENGTH) throw ApiException.badRequest("chat.message.too-long", MAX_LENGTH);
        if (!OPEN_STATUSES.contains(statusOf(conversation))) throw ApiException.conflict("chat.closed");
        slowDown(userId);

        String masked = ScamPatterns.removeContacts(body);
        boolean hidden = !masked.equals(body);
        if (masked.isBlank()) masked = "…";
        Instant now = Instant.now();
        Message message = conversations.addMessage(conversationId, userId, masked, hidden, now);
        conversations.markRead(conversation, userId, now);

        UUID other = conversation.other(userId);
        JobSummary job = jobs.findById(conversation.jobId()).orElse(null);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("conversationId", conversationId.toString());
        params.put("name", nameOf(userId, conversation));
        params.put("jobTitleBn", job == null ? null : job.titleBn());
        params.put("jobTitleEn", job == null ? null : job.titleEn());
        params.put("preview", preview(masked));
        notifications.notifyGrouped(other, NotificationStore.Type.MESSAGE, params, "/messages/" + conversationId,
                "conversation:" + conversationId);
        Map<String, String> event = Map.of("conversationId", conversationId.toString());
        live.push(other, "message", event);
        live.push(userId, "message", event);   // the sender's other tabs
        return message;
    }

    /** Everything in the conversation is read for this person, and its message notification too. */
    void read(UUID userId, UUID conversationId) {
        Conversation conversation = mine(userId, conversationId);
        conversations.markRead(conversation, userId, Instant.now());
        notifications.readGroup(userId, "conversation:" + conversationId);
        live.push(userId, "message", Map.of("conversationId", conversationId.toString(), "read", true));
    }

    @Transactional(readOnly = true)
    int unread(UUID userId) {
        return conversations.unreadFor(userId);
    }

    // ---- helpers

    private Conversation mine(UUID userId, UUID conversationId) {
        return conversations.find(conversationId).filter(found -> found.has(userId))
                .orElseThrow(() -> ApiException.notFound("chat.not-found"));
    }

    private Thread thread(UUID userId, Conversation conversation, Listed listed) {
        JobSummary job = jobs.findById(conversation.jobId()).orElse(null);
        ApplicationStatus status = statusOf(conversation);
        boolean open = OPEN_STATUSES.contains(status);
        boolean otherIsEmployer = conversation.seekerUserId().equals(userId);
        UUID other = conversation.other(userId);
        return new Thread(conversation, job == null ? null : job.titleBn(), job == null ? null : job.titleEn(),
                nameOf(other, conversation), otherIsEmployer, status, open, listed);
    }

    /** The application's status now (an application's conversation goes with it, so it is always there). */
    private ApplicationStatus statusOf(Conversation conversation) {
        return hiring.applicationForSeeker(conversation.seekerUserId(), conversation.applicationId()).status();
    }

    /** The business name for the employer, the profile name for the job seeker. */
    private String nameOf(UUID userId, Conversation conversation) {
        if (conversation.employerUserId().equals(userId)) {
            return employers.findByOwner(userId).map(EmployerSummary::name).orElse(null);
        }
        return seekers.findByOwner(userId).map(SeekerSummary::fullName).orElse(null);
    }

    private static String preview(String body) {
        String oneLine = body.replaceAll("\\s+", " ");
        return oneLine.length() <= 80 ? oneLine : oneLine.substring(0, 79) + "…";
    }

    private void slowDown(UUID userId) {
        Instant now = Instant.now();
        List<Instant> times = recent.computeIfAbsent(userId, id -> new ArrayList<>());
        synchronized (times) {
            times.removeIf(at -> at.isBefore(now.minusSeconds(60)));
            if (times.size() >= PER_MINUTE) throw ApiException.tooMany("chat.too-fast");
            times.add(now);
        }
    }
}
