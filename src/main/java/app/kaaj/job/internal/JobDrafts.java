package app.kaaj.job.internal;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import app.kaaj.job.Finding;
import app.kaaj.job.JobContent;
import app.kaaj.job.JobRuleChecks;
import app.kaaj.seeker.JobType;
import app.kaaj.seeker.WagePeriod;
import app.kaaj.seeker.WorkShift;
import app.kaaj.shared.ApiException;
import app.kaaj.shared.DocumentCode;
import app.kaaj.shared.ScamPatterns;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Model: the AI job-post assistant (M3-5). One sentence in Bangla, Banglish or English becomes a draft of the "Post a
 * job" form in both languages, with questions for anything missing and the rule findings (context file §10.4). Nothing
 * is saved or published here: the employer edits the draft in the form and submits it, and screening checks it again.
 * <p>
 * The numbers come from the employer's own words first ({@link SentenceFacts}: openings, wage, hours, place); the AI
 * ({@link JobDrafter}, Gemini) writes the titles and descriptions and fills what the rules couldn't read. Its answer
 * is checked in Java: the occupation and skills must exist in the Taxonomy, a wage needs digits in the sentence,
 * contact details are removed and {@link JobRuleChecks} runs on the result. Without an AI, or when it fails, the draft
 * is written from templates ({@link DraftTemplate}), so the employer always gets a usable form.
 * <p>
 * Each employer may ask for {@code kaaj.jobs.drafts-per-day} drafts a day (20), counted in memory. The same sentence
 * asked again is answered from a small cache, without a new AI call.
 */
@Service
class JobDrafts {

    static final int MIN_TEXT = 3;
    static final int MAX_TEXT = 500;
    private static final int MAX_QUESTIONS = 8;
    private static final int CACHE_SIZE = 200;
    private static final Pattern DRIVING = Pattern.compile("driver$|^delivery-rider$");

    /** Topics the rule questions already ask about; an AI question about one of them is left out. */
    private static final Map<String, Pattern> TOPICS = Map.of(
            "holiday", Pattern.compile("holiday|day off|off day|chuti|ছুটি", Pattern.CASE_INSENSITIVE),
            "overtime", Pattern.compile("overtime|ওভারটাইম|অতিরিক্ত", Pattern.CASE_INSENSITIVE),
            "licence", Pattern.compile("licen[cs]e|লাইসেন্স", Pattern.CASE_INSENSITIVE),
            "wage", Pattern.compile("wage|salary|pay\\b|বেতন|মজুরি", Pattern.CASE_INSENSITIVE),
            "hours", Pattern.compile("hours|time|সময়", Pattern.CASE_INSENSITIVE),
            "place", Pattern.compile("place|location|where|area|কোথায়|জায়গা|এলাকা", Pattern.CASE_INSENSITIVE),
            "openings", Pattern.compile("how many|কতজন|কত জন", Pattern.CASE_INSENSITIVE));

    private final JobDrafter drafter;
    private final OccupationFinder finder;
    private final int perDay;
    private final Clock clock;
    private final Map<UUID, Usage> usage = new ConcurrentHashMap<>();
    private final Map<String, JobDraft> cache = Collections.synchronizedMap(new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, JobDraft> eldest) {
            return size() > CACHE_SIZE;
        }
    });

    private record Usage(LocalDate day, int count) {}

    /** The draft while it is put together; the questions are added last. */
    private record Draft(
            String source, String titleBn, String titleEn, String descriptionBn, String descriptionEn,
            String occupation, JobType jobType, WorkShift shift, Integer openings,
            Integer wageMin, Integer wageMax, WagePeriod wagePeriod, String hours, String areaName,
            List<JobViews.SkillName> skills, List<String> requiredDocuments, List<String> benefits,
            List<String> aiQuestions, List<Finding> findings) {}

    @Autowired
    JobDrafts(JobDrafter drafter, OccupationFinder finder, @Value("${kaaj.jobs.drafts-per-day:20}") int perDay) {
        this(drafter, finder, perDay, Clock.system(Job.BANGLADESH));
    }

    JobDrafts(JobDrafter drafter, OccupationFinder finder, int perDay, Clock clock) {
        this.drafter = drafter;
        this.finder = finder;
        this.perDay = perDay;
        this.clock = clock;
    }

    JobViews.JobDraftView draft(UUID userId, String sentence, Locale locale) {
        String text = sentence == null ? "" : sentence.strip();
        if (text.length() < MIN_TEXT || text.length() > MAX_TEXT) throw ApiException.badRequest("job.draft.text", MAX_TEXT);
        countAgainstLimit(userId);

        // The sentence itself: money requests block, contact details are removed, unfair requirements nudge.
        List<Finding> findings = new ArrayList<>();
        for (Finding finding : JobRuleChecks.checkText(text)) {
            findings.add(Finding.CONTACT_DETAILS.equals(finding.code())
                    ? new Finding(Finding.Kind.REMOVED, finding.code(), finding.quote()) : finding);
        }
        String cleaned = ScamPatterns.removeContacts(text);
        SentenceFacts facts = SentenceFacts.read(cleaned);
        OccupationFinder.Match match = finder.occupationIn(cleaned).orElse(null);
        String language = "en".equals(locale.getLanguage()) ? "English" : "Bangla";

        Draft draft = ask(cleaned, language)
                .map(answer -> fromAi(answer, facts, match))
                .orElseGet(() -> fromTemplate(facts, match));

        // The draft as a post: the same rule checks as on submit (a long day, anything the AI wrote).
        JobContent content = new JobContent(null, null, draft.titleBn(), draft.titleEn(), draft.descriptionBn(),
                draft.descriptionEn(), draft.wageMin(), draft.wageMax(), draft.wagePeriod(), draft.hours(),
                draft.openings() == null ? 1 : draft.openings(), draft.areaName(), null, null, null, null);
        Set<Finding> all = new LinkedHashSet<>(findings);
        all.addAll(draft.findings());
        JobRuleChecks.check(content).stream()
                .filter(finding -> !Finding.WAGE_MISSING.equals(finding.code()))   // asked as a question instead
                .forEach(all::add);
        List<Finding> allFindings = List.copyOf(all);

        return new JobViews.JobDraftView(draft.source(), draft.titleBn(), draft.titleEn(), draft.descriptionBn(),
                draft.descriptionEn(), draft.occupation(), draft.jobType(), draft.shift(), draft.openings(),
                draft.wageMin(), draft.wageMax(), draft.wagePeriod(), draft.hours(), draft.areaName(), draft.skills(),
                draft.requiredDocuments(), draft.benefits(), questions(draft, facts), allFindings,
                JobRuleChecks.blocks(allFindings));
    }

    // ---------------------------------------------------------------- the template (no AI)

    private static Draft fromTemplate(SentenceFacts facts, OccupationFinder.Match match) {
        String[] titles = DraftTemplate.titles(match);
        return new Draft("TEMPLATE", titles[0], titles[1],
                DraftTemplate.descriptionBn(titles[0], facts), DraftTemplate.descriptionEn(titles[1], facts),
                match == null ? null : match.occupation().code(), facts.jobType(), facts.shift(), facts.openings(),
                facts.wageMin(), facts.wageMax(), facts.wagePeriod(), facts.hours(), facts.place(),
                List.of(), List.of(), List.of(), List.of(), List.of());
    }

    // ---------------------------------------------------------------- the AI draft, checked

    private Optional<JobDraft> ask(String cleaned, String language) {
        String key = hash(language + "\n" + cleaned);
        JobDraft cached = cache.get(key);
        if (cached != null) return Optional.of(cached);
        Optional<JobDraft> answer = drafter.draft(cleaned, language);
        answer.ifPresent(draft -> cache.put(key, draft));
        return answer;
    }

    /** The AI's answer with every value checked; the employer's own numbers win over the AI's. */
    private Draft fromAi(JobDraft answer, SentenceFacts facts, OccupationFinder.Match sentenceMatch) {
        Draft template = fromTemplate(facts, sentenceMatch);
        List<Finding> findings = new ArrayList<>();

        OccupationFinder.Match match = sentenceMatch;
        if (match == null && answer.occupation() != null) match = finder.occupationIn(answer.occupation()).orElse(null);
        String[] titles = DraftTemplate.titles(match);
        String occupation = match == null ? null : match.occupation().code();

        // The wage: the employer's words first; the AI's only when the sentence has digits and a period Kaaj uses.
        Integer wageMin = facts.wageMin();
        Integer wageMax = facts.wageMax();
        WagePeriod period = facts.wagePeriod();
        if (wageMin == null && facts.hasDigits() && !facts.otherPeriod() && answer.wagePeriod() != null) {
            Integer low = wage(answer.wageMin());
            Integer high = wage(answer.wageMax());
            if (low == null) low = high;
            if (high == null) high = low;
            WagePeriod aiPeriod = switch (answer.wagePeriod()) {
                case DAY -> WagePeriod.DAILY;
                case MONTH -> WagePeriod.MONTHLY;
                case HOUR, WEEK, PIECE -> null;
            };
            if (low != null && aiPeriod != null) {
                wageMin = Math.min(low, high);
                wageMax = Math.max(low, high);
                period = aiPeriod;
            }
        }
        String hours = facts.hours() != null ? facts.hours()
                : answer.hours() != null && JobRules.HOURS.matcher(answer.hours().strip()).matches() ? answer.hours().strip()
                : null;
        Integer openings = facts.openings() != null ? facts.openings()
                : answer.openings() != null && answer.openings() >= 1 && answer.openings() <= JobRules.MAX_OPENINGS
                        ? answer.openings() : null;
        String place = facts.place() != null ? facts.place() : clean(answer.place(), 120, findings);

        List<JobViews.SkillName> skills = new ArrayList<>();
        for (String name : list(answer.requiredSkills(), JobRules.MAX_SKILLS)) {
            finder.skill(occupation, name)
                    .map(skill -> new JobViews.SkillName(skill.en(), skill.bn()))
                    .filter(skill -> !skills.contains(skill))
                    .ifPresent(skills::add);
        }
        List<String> documents = facts.mentionsLicence() ? documents(answer.requiredDocuments()) : List.of();
        for (String requirement : list(answer.requirementsToReview(), 5)) {
            String quote = clean(requirement, 120, findings);
            if (quote != null) findings.add(new Finding(Finding.Kind.NUDGE, Finding.UNFAIR_REQUIREMENT, quote));
        }
        List<String> questions = new ArrayList<>();
        for (String question : list(answer.questionsForEmployer(), 6)) {
            String text = ScamPatterns.removeContacts(question);
            if (text.length() <= 200) questions.add(text);
        }
        List<String> benefits = new ArrayList<>();
        for (String benefit : list(answer.benefits(), 5)) {
            String text = clean(benefit, 120, findings);
            if (text != null) benefits.add(text);
        }
        return new Draft("AI",
                firstText(clean(answer.titleBn(), JobRules.MAX_TITLE_LENGTH, findings), titles[0]),
                firstText(clean(answer.titleEn(), JobRules.MAX_TITLE_LENGTH, findings), titles[1]),
                firstText(clean(answer.descriptionBn(), 4000, findings), template.descriptionBn()),
                firstText(clean(answer.descriptionEn(), 4000, findings), template.descriptionEn()),
                occupation,
                answer.jobType() == null ? facts.jobType() : JobType.valueOf(answer.jobType().name()),
                answer.shift() == null ? facts.shift() : WorkShift.valueOf(answer.shift().name()),
                openings, wageMin, wageMax, wageMin == null ? null : period, hours, place, List.copyOf(skills),
                documents, List.copyOf(benefits), List.copyOf(questions), findings);
    }

    // ---------------------------------------------------------------- questions

    /** The rule questions (worded by the web app in either language), then the AI's own on other topics. */
    private static List<JobViews.DraftQuestion> questions(Draft draft, SentenceFacts facts) {
        List<String> codes = new ArrayList<>();
        if (draft.titleBn() == null && draft.titleEn() == null) codes.add("title");
        if (draft.openings() == null) codes.add("openings");
        if (draft.wageMin() == null) codes.add("wage");
        if (draft.hours() == null) codes.add("hours");
        else if (JobRuleChecks.isLongDay(draft.hours()) && !facts.mentionsOvertime()) codes.add("overtime");
        if (draft.areaName() == null) codes.add("place");
        if (!facts.mentionsHoliday()) codes.add("holiday");
        if (draft.occupation() != null && DRIVING.matcher(draft.occupation()).find() && draft.requiredDocuments().isEmpty()) {
            codes.add("licence");
        }
        if ("TEMPLATE".equals(draft.source())) codes.add("duties");

        List<JobViews.DraftQuestion> questions = new ArrayList<>();
        for (String code : codes) questions.add(new JobViews.DraftQuestion(code, null));
        for (String question : draft.aiQuestions()) {
            if (questions.size() >= MAX_QUESTIONS) break;
            boolean asked = TOPICS.entrySet().stream()
                    .anyMatch(topic -> codes.contains(topic.getKey()) && topic.getValue().matcher(question).find())
                    || questions.stream().anyMatch(q -> question.equalsIgnoreCase(q.text()));
            if (!asked) questions.add(new JobViews.DraftQuestion("ai", question));
        }
        return List.copyOf(questions);
    }

    // ---------------------------------------------------------------- the daily limit

    private void countAgainstLimit(UUID userId) {
        LocalDate today = LocalDate.now(clock);
        Usage used = usage.merge(userId, new Usage(today, 1),
                (old, first) -> old.day().equals(today) ? new Usage(today, old.count() + 1) : first);
        if (used.count() > perDay) throw ApiException.tooMany("job.draft.limit", perDay);
    }

    // ---------------------------------------------------------------- helpers

    /** Trims, removes contact details (noting it) and caps the length; blank becomes null. */
    private static String clean(String text, int max, List<Finding> findings) {
        if (text == null || text.isBlank()) return null;
        String cleaned = text.strip();
        if (ScamPatterns.hasContacts(cleaned)) {
            cleaned = ScamPatterns.removeContacts(cleaned);
            Finding removed = new Finding(Finding.Kind.REMOVED, Finding.CONTACT_DETAILS, null);
            if (!findings.contains(removed)) findings.add(removed);
        }
        if (cleaned.isBlank()) return null;
        return cleaned.length() <= max ? cleaned : cleaned.substring(0, max).strip();
    }

    private static String firstText(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }

    private static Integer wage(Integer value) {
        return value != null && value > 0 && value <= JobRules.MAX_WAGE ? value : null;
    }

    private static List<String> list(List<String> values, int max) {
        if (values == null) return List.of();
        return values.stream().filter(v -> v != null && !v.isBlank()).map(String::strip).limit(max).toList();
    }

    /** Driving licence codes from the AI's words, only when the employer mentioned a licence. */
    private static List<String> documents(List<String> named) {
        Set<String> codes = new LinkedHashSet<>();
        for (String document : list(named, JobRules.MAX_DOCUMENTS)) {
            String text = document.toLowerCase(Locale.ROOT);
            boolean professional = !text.contains("non-professional") && !text.contains("non professional");
            String prefix = professional ? "DRIVING_PRO_" : "DRIVING_";
            if (text.contains("motorcycle") || text.contains("motorbike")) codes.add(prefix + "MOTORCYCLE");
            else if (text.contains("heavy")) codes.add(prefix + "HEAVY");
            else if (text.contains("medium")) codes.add(prefix + "MEDIUM");
            else if (text.contains("light")) codes.add(prefix + "LIGHT");
        }
        return codes.stream().filter(code -> DocumentCode.parse(code).isPresent()).toList();
    }

    private static String hash(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
