package app.kaaj.messaging.internal;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import app.kaaj.application.ApplicationStatus;
import app.kaaj.application.ApplicationStatusChanged;
import app.kaaj.application.ApplicationSubmitted;
import app.kaaj.application.ApplicationSummary;
import app.kaaj.application.Hiring;
import app.kaaj.credential.CredentialExpiring;
import app.kaaj.employer.EmployerDirectory;
import app.kaaj.employer.EmployerRejected;
import app.kaaj.employer.EmployerSummary;
import app.kaaj.employer.EmployerVerified;
import app.kaaj.job.JobDirectory;
import app.kaaj.job.JobSummary;
import app.kaaj.matching.NewMatchesFound;
import app.kaaj.messaging.internal.ConversationStore.Conversation;
import app.kaaj.messaging.internal.NotificationStore.Type;
import app.kaaj.seeker.SeekerDirectory;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.shared.DocumentCode;
import app.kaaj.trust.JobRemovedAsScam;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Model: turns other modules' events into notifications, after their transaction commits, on its own thread. Each
 * notification carries values, not sentences: the web app writes it in the reader's language.
 */
@Component
class NotificationListeners {

    /** What a job seeker hears about; APPLIED and WITHDRAWN are their own doing. */
    private static final Set<ApplicationStatus> TOLD_TO_SEEKER = Set.of(ApplicationStatus.VIEWED,
            ApplicationStatus.SHORTLISTED, ApplicationStatus.INTERVIEWED, ApplicationStatus.HIRED,
            ApplicationStatus.NOT_SELECTED);

    private final NotificationService notifications;
    private final ConversationStore conversations;
    private final JobDirectory jobs;
    private final EmployerDirectory employers;
    private final SeekerDirectory seekers;
    private final Hiring hiring;

    NotificationListeners(NotificationService notifications, ConversationStore conversations, JobDirectory jobs,
                          EmployerDirectory employers, SeekerDirectory seekers, Hiring hiring) {
        this.notifications = notifications;
        this.conversations = conversations;
        this.jobs = jobs;
        this.employers = employers;
        this.seekers = seekers;
        this.hiring = hiring;
    }

    /** The employer: one unread notification per post, its count going up with every new applicant. */
    @ApplicationModuleListener
    void on(ApplicationSubmitted event) {
        UUID employerUserId = ownerOf(event.employerId());
        JobSummary job = jobs.findById(event.jobId()).orElse(null);
        if (employerUserId == null || job == null) return;
        Map<String, Object> params = jobParams(job);
        params.put("name", seekers.findByOwner(event.seekerUserId()).map(SeekerSummary::fullName).orElse(null));
        notifications.notifyGrouped(employerUserId, Type.APPLICATION_RECEIVED, params,
                "/employer/jobs/" + job.id() + "/applicants", "applicants:" + job.id());
    }

    /**
     * A withdrawal goes to the employer; the employer's decisions go to the job seeker. From the shortlist on, the chat
     * is opened for both, so it is in their messages at once and the shortlist notification leads to it.
     */
    @ApplicationModuleListener
    void on(ApplicationStatusChanged event) {
        JobSummary job = jobs.findById(event.jobId()).orElse(null);
        UUID employerUserId = ownerOf(event.employerId());
        if (job == null || employerUserId == null) return;
        Map<String, Object> params = jobParams(job);
        params.put("applicationId", event.applicationId().toString());
        if (event.to() == ApplicationStatus.WITHDRAWN) {
            params.put("name", seekers.findByOwner(event.seekerUserId()).map(SeekerSummary::fullName).orElse(null));
            notifications.notify(employerUserId, Type.APPLICATION_WITHDRAWN, params,
                    "/employer/jobs/" + job.id() + "/applicants");
            return;
        }
        if (!TOLD_TO_SEEKER.contains(event.to())) return;
        // The status now, not the event's: two quick changes (viewed, then shortlisted) are handled on separate threads
        // and may finish in either order, and the notification must end on the latest one.
        ApplicationSummary application = hiring.applicationForSeeker(event.seekerUserId(), event.applicationId());
        ApplicationStatus now = application.status();
        if (!TOLD_TO_SEEKER.contains(now)) return;
        String link = "/seeker/applications";
        if (ChatService.OPEN_STATUSES.contains(now)) {
            Conversation chat = conversations.open(application.id(), job.id(), employerUserId, event.seekerUserId());
            if (now == ApplicationStatus.SHORTLISTED) link = "/messages/" + chat.id();
        }
        params.put("status", now.name());
        params.put("employerName", job.employerName());
        notifications.notifyGrouped(event.seekerUserId(), Type.APPLICATION_STATUS, params, link,
                "application:" + event.applicationId());
    }

    /**
     * New matching jobs (M3-1): matching already chose the job seekers (score, travel radius, documents) and keeps to
     * 3 a day for each person. Once per person and post.
     */
    @ApplicationModuleListener
    void on(NewMatchesFound event) {
        JobSummary job = jobs.findById(event.jobId()).orElse(null);
        if (job == null || event.seekerUserIds().isEmpty()) return;
        Map<UUID, SeekerSummary> people = seekers.findAllByOwner(event.seekerUserIds());
        for (UUID seekerUserId : event.seekerUserIds()) {
            Double km = distanceKm(job, people.get(seekerUserId));
            Map<String, Object> params = jobParams(job);
            params.put("employerName", job.employerName());
            params.put("areaName", job.areaName());
            params.put("remote", job.remote());
            params.put("km", km == null ? null : Math.round(km * 10) / 10.0);
            notifications.notifyOnce(seekerUserId, Type.JOB_MATCH, params, "/jobs/" + job.id(), "job:" + job.id());
        }
    }

    /** Everyone who applied to a post removed as a scam is warned (M3-6). */
    @ApplicationModuleListener
    void on(JobRemovedAsScam event) {
        UUID employerUserId = ownerOf(event.employerId());
        JobSummary job = jobs.findById(event.jobId()).orElse(null);
        if (employerUserId == null || job == null) return;
        for (ApplicationSummary application : hiring.applicationsForJob(employerUserId, event.jobId())) {
            notifications.notifyOnce(application.seekerUserId(), Type.JOB_REMOVED, jobParams(job), "/seeker/applications",
                    "removed:" + event.jobId());
        }
    }

    /** A verified licence or certificate expires within 30 days (M1-1): renew it and upload the new one. */
    @ApplicationModuleListener
    void on(CredentialExpiring event) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("documentId", event.documentId().toString());
        params.put("codes", event.codes().stream().map(DocumentCode::value).toList());
        params.put("expiresOn", event.expiresOn().toString());
        notifications.notifyOnce(event.userId(), Type.DOCUMENT_EXPIRING, params, "/seeker/documents",
                "expiring:" + event.documentId());
    }

    /** The employer hears the admin's decision on their business profile (M1-3). */
    @ApplicationModuleListener
    void on(EmployerVerified event) {
        notifications.notify(event.ownerId(), Type.EMPLOYER_VERIFIED, Map.of(), "/employer/jobs");
    }

    @ApplicationModuleListener
    void on(EmployerRejected event) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("reason", event.reason());
        notifications.notify(event.ownerId(), Type.EMPLOYER_REJECTED, params, "/employer/profile");
    }

    private UUID ownerOf(UUID employerId) {
        return employers.findById(employerId).map(EmployerSummary::ownerId).orElse(null);
    }

    private static Map<String, Object> jobParams(JobSummary job) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("jobId", job.id().toString());
        params.put("jobTitleBn", job.titleBn());
        params.put("jobTitleEn", job.titleEn());
        return params;
    }

    /** Straight-line distance between the post and the job seeker's home, or null if either has no map point. */
    static Double distanceKm(JobSummary job, SeekerSummary seeker) {
        if (seeker == null || job.remote() || job.latitude() == null || job.longitude() == null
                || seeker.homeLatitude() == null || seeker.homeLongitude() == null) {
            return null;
        }
        return haversineKm(job.latitude(), job.longitude(), seeker.homeLatitude(), seeker.homeLongitude());
    }

    static double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
        return 6371.0 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
