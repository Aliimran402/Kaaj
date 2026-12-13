package app.kaaj.matching.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.StringJoiner;

import app.kaaj.job.JobContent;
import app.kaaj.job.JobSummary;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.DocumentCode;
import app.kaaj.shared.ScamPatterns;
import org.springframework.stereotype.Component;

/**
 * Model: the text embedded for a profile or a post. Both use one recipe, with taxonomy names in English and Bangla, so
 * their vectors compare (context file §10.5):
 * <pre>
 *   Occupation: Pickup / truck driver / পিকআপ / ট্রাক ড্রাইভার (5 years). Skills: Light vehicle driving / হালকা যান চালানো.
 *   Documents: professional light vehicle driving licence / পেশাদার হালকা যানের ড্রাইভিং লাইসেন্স. Shift: day / দিন.
 *
 *   Job: Pickup / truck driver / পিকআপ / ট্রাক ড্রাইভার. Title: Pickup driver / পিকআপ চালক. Skills: …. Documents: ….
 *   Experience: 2 years. Shift: day / দিন. Job type: full time / ফুল টাইম. Duties: ….
 * </pre>
 * A profile's text never holds the name, phone number, address or anything the person didn't choose to share for
 * matching; documents count only once verified (M1-1). A post's title and duties lose phone numbers, e-mail addresses
 * ({@link ScamPatterns#removeContacts}) and links, and the duties are cut to {@link #MAX_DUTIES} characters.
 */
@Component
class EmbeddingText {
    static final int MAX_DUTIES = 400;
    private static final java.util.regex.Pattern LINK =
            java.util.regex.Pattern.compile("(?i)\\b(?:https?://|www\\.)\\S+");

    private final TaxonomyTerms terms;

    EmbeddingText(TaxonomyTerms terms) {
        this.terms = terms;
    }

    /** A job seeker's profile, with the codes of their verified documents. */
    String profile(SeekerSummary profile, Collection<DocumentCode> documents) {
        StringBuilder text = new StringBuilder("Occupation: ").append(terms.occupationNames(profile.primaryOccupation()));
        if (profile.experienceYears() != null && profile.experienceYears() > 0) {
            text.append(" (").append(profile.experienceYears()).append(profile.experienceYears() == 1 ? " year)" : " years)");
        }
        text.append('.');
        List<String> others = profile.otherOccupations().stream().map(terms::occupationNames).toList();
        if (!others.isEmpty()) text.append(" Also: ").append(String.join("; ", others)).append('.');
        appendSkills(text, profile.skills());
        appendDocuments(text, documents);
        if (!profile.shifts().isEmpty()) {
            StringJoiner shifts = new StringJoiner(", ");
            for (WorkShift shift : WorkShift.values()) {
                if (profile.shifts().contains(shift)) shifts.add(shift(shift));
            }
            text.append(" Shift: ").append(shifts).append('.');
        }
        if (profile.jobType() != null) text.append(" Job type: ").append(jobType(profile.jobType())).append('.');
        return text.toString();
    }

    /** A post; {@code content} (its descriptions) may be null. */
    String job(JobSummary job, JobContent content) {
        StringBuilder text = new StringBuilder("Job: ").append(terms.occupationNames(job.occupation())).append('.');
        String title = both(job.titleEn(), job.titleBn());
        if (!title.isEmpty()) text.append(" Title: ").append(withoutContacts(title)).append('.');
        appendSkills(text, job.skills());
        appendDocuments(text, job.requiredDocuments().stream()
                .flatMap(code -> DocumentCode.parse(code).stream()).toList());
        if (job.minExperienceYears() != null && job.minExperienceYears() > 0) {
            text.append(" Experience: ").append(job.minExperienceYears())
                    .append(job.minExperienceYears() == 1 ? " year." : " years.");
        }
        if (job.shift() != null) text.append(" Shift: ").append(shift(job.shift())).append('.');
        if (job.jobType() != null) text.append(" Job type: ").append(jobType(job.jobType())).append('.');
        String duties = content == null ? "" : duties(content);
        if (!duties.isEmpty()) text.append(" Duties: ").append(duties);
        return text.toString();
    }

    /** SHA-256 of the text, in hex: the stored vector is current while this stays the same. */
    static String hash(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is part of every Java runtime", e);
        }
    }

    // ---------------------------------------------------------------- the parts

    private void appendSkills(StringBuilder text, List<String> skills) {
        Set<String> names = new LinkedHashSet<>();
        for (String skill : skills) {
            if (skill != null && !skill.isBlank()) names.add(terms.skillNames(skill));
        }
        if (!names.isEmpty()) text.append(" Skills: ").append(String.join(", ", names)).append('.');
    }

    private void appendDocuments(StringBuilder text, Collection<DocumentCode> documents) {
        Set<String> names = new LinkedHashSet<>();
        for (DocumentCode code : documents) names.add(document(code));
        if (!names.isEmpty()) text.append(" Documents: ").append(String.join(", ", names)).append('.');
    }

    private String duties(JobContent content) {
        String description = content.descriptionEn() != null && !content.descriptionEn().isBlank()
                ? content.descriptionEn() : content.descriptionBn();
        if (description == null) return "";
        String clean = withoutContacts(description);
        if (clean.length() <= MAX_DUTIES) return clean;
        int cut = clean.lastIndexOf(' ', MAX_DUTIES);
        return clean.substring(0, cut > MAX_DUTIES / 2 ? cut : MAX_DUTIES) + " …";
    }

    /** Without phone numbers, e-mail addresses and links, on one line. */
    private static String withoutContacts(String text) {
        String clean = LINK.matcher(ScamPatterns.removeContacts(text)).replaceAll("…");
        return clean.replaceAll("…(?:[\\s,;/]*…)+", "…").replaceAll("\\s+", " ").strip();
    }

    /** A document code in words, in English and Bangla. */
    String document(DocumentCode code) {
        if (code.isCertificate()) {
            String trade = code.trade().orElse("");
            return terms.occupationNames(trade) + " certificate / সনদ";
        }
        String[] vehicle = switch (code.licenceClass().orElseThrow()) {
            case MOTORCYCLE -> new String[] {"motorcycle", "মোটরসাইকেলের"};
            case THREE_WHEELER -> new String[] {"three-wheeler", "থ্রি-হুইলারের"};
            case LIGHT -> new String[] {"light vehicle", "হালকা যানের"};
            case MEDIUM -> new String[] {"medium vehicle", "মাঝারি যানের"};
            case HEAVY -> new String[] {"heavy vehicle", "ভারী যানের"};
        };
        return code.professional()
                ? "professional " + vehicle[0] + " driving licence / পেশাদার " + vehicle[1] + " ড্রাইভিং লাইসেন্স"
                : vehicle[0] + " driving licence / " + vehicle[1] + " ড্রাইভিং লাইসেন্স";
    }

    private static String shift(WorkShift shift) {
        return switch (shift) {
            case DAY -> "day / দিন";
            case NIGHT -> "night / রাত";
            case FLEXIBLE -> "flexible / যেকোনো সময়";
        };
    }

    private static String jobType(JobType type) {
        return switch (type) {
            case FULL_TIME -> "full time / ফুল টাইম";
            case PART_TIME -> "part time / পার্ট টাইম";
            case TEMPORARY -> "temporary / অস্থায়ী";
        };
    }

    private static String both(String en, String bn) {
        boolean hasEn = en != null && !en.isBlank();
        boolean hasBn = bn != null && !bn.isBlank();
        if (hasEn && hasBn && !en.strip().equals(bn.strip())) return en.strip() + " / " + bn.strip();
        if (hasEn) return en.strip();
        return hasBn ? bn.strip() : "";
    }
}
