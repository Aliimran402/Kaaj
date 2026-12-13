package app.kaaj.matching.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import app.kaaj.job.JobSummary;
import app.kaaj.seeker.SeekerSummary;
import app.kaaj.seeker.WorkShift;
import com.google.genai.Client;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * How well the real embeddings rank: eight made-up job seekers and twelve made-up posts are embedded with Gemini
 * ({@code gemini-embedding-2}, the GEMINI_API_KEY of the environment or of {@code .env}), scored with
 * {@link MatchScorer}, and each person's own kind of work must be in their top three, by the score and by the
 * similarity alone. No database. Off by default, as it calls Gemini (free tier: made-up data only):
 * <pre>
 *   ./mvnw test -Dtest=MatchingEvalTests -Dai-eval=true
 * </pre>
 */
@Tag("ai-eval")
@EnabledIfSystemProperty(named = "ai-eval", matches = "true")
class MatchingEvalTests {

    record Case(SeekerSummary person, String expectedTitle) {}

    @Test
    void eachPersonFindsTheirKindOfWorkInTheirTopThree() throws IOException {
        String key = key();
        assumeTrue(key != null && !key.isBlank(), "GEMINI_API_KEY is not set");
        GeminiEmbedder embedder = new GeminiEmbedder(Client.builder().apiKey(key).build(), "gemini-embedding-2", key,
                Duration.ofSeconds(30));
        TaxonomyTerms terms = TestTaxonomy.terms();
        EmbeddingText texts = new EmbeddingText(terms);
        MatchScorer scorer = new MatchScorer(terms, MatchSettings.defaults());

        List<JobSummary> posts = List.of(
                post("pickup-driver", "পিকআপ চালক", "Pickup driver for a transport company", "Light vehicle driving"),
                post("car-driver", "প্রাইভেট কার চালক", "Family car driver", "Light vehicle driving"),
                post("sewing-operator", "ওভারলক অপারেটর", "Overlock machine operator", "Overlock machine"),
                post("garment-helper", "গার্মেন্টস হেলপার", "Garment helper, finishing section", "Thread cutting and folding"),
                post("cook", "রেস্টুরেন্টের বাবুর্চি", "Cook for a Bangladeshi restaurant", "Bangladeshi cooking"),
                post("kitchen-helper", "কিচেন হেলপার", "Kitchen helper", "Food hygiene"),
                post("security-guard", "সিকিউরিটি গার্ড", "Night security guard for a shopping mall", "CCTV monitoring"),
                post("electrician", "ইলেকট্রিশিয়ান", "Electrician for flat wiring", "House wiring"),
                post("delivery-rider", "ডেলিভারি রাইডার", "Food delivery rider with own motorcycle", "Motorcycle riding"),
                post("mason", "রাজমিস্ত্রি", "Mason for a building site", "Brick work"),
                post("cashier", "ক্যাশিয়ার", "Supermarket cashier", "Cash handling"),
                post("loader", "লোডার", "Loader at a warehouse", "Loading and unloading"));
        List<Case> cases = List.of(
                new Case(person("Rahim", "pickup-driver", "Light vehicle driving", "Route knowledge – Dhaka"),
                        "Pickup driver for a transport company"),
                new Case(person("Shirin", "sewing-operator", "Overlock machine", "Single needle machine"),
                        "Overlock machine operator"),
                new Case(person("Rina", "cook", "Bangladeshi cooking", "Food hygiene"),
                        "Cook for a Bangladeshi restaurant"),
                new Case(person("Jamal", "security-guard", "CCTV monitoring"),
                        "Night security guard for a shopping mall"),
                new Case(person("Kamal", "electrician", "House wiring"), "Electrician for flat wiring"),
                new Case(person("Moni", "delivery-rider", "Motorcycle riding"), "Food delivery rider with own motorcycle"),
                new Case(person("Sohel", "mason", "Brick work"), "Mason for a building site"),
                new Case(person("Nasrin", "cashier", "Cash handling"), "Supermarket cashier"));

        List<float[]> postVectors = embedder.embed(posts.stream().map(p -> texts.job(p, null)).toList()).orElseThrow();
        List<float[]> personVectors = embedder.embed(cases.stream()
                .map(c -> texts.profile(c.person(), List.of())).toList()).orElseThrow();

        List<String> misses = new ArrayList<>();
        StringBuilder report = new StringBuilder("Matching eval with gemini-embedding-2:\n");
        for (int i = 0; i < cases.size(); i++) {
            Case c = cases.get(i);
            MatchFacts.Seeker me = MatchFacts.Seeker.of(c.person(), List.of(), 10, terms);
            record Scored(String title, double similarity, double score) {}
            List<Scored> scored = new ArrayList<>();
            for (int j = 0; j < posts.size(); j++) {
                double similarity = Vectors.cosine(personVectors.get(i), postVectors.get(j));
                MatchScorer.Match match = scorer.score(me, MatchFacts.Job.of(posts.get(j), 0.5), 3.0, similarity);
                scored.add(new Scored(posts.get(j).titleEn(), similarity, match.score()));
            }
            List<String> byScore = scored.stream().sorted(Comparator.comparingDouble(Scored::score).reversed())
                    .map(Scored::title).limit(3).toList();
            List<String> bySimilarity = scored.stream().sorted(Comparator.comparingDouble(Scored::similarity).reversed())
                    .map(Scored::title).limit(3).toList();
            Scored expected = scored.stream().filter(s -> s.title().equals(c.expectedTitle())).findFirst().orElseThrow();
            report.append("  %-8s expected %.3f similarity, %.2f score; top by score: %s%n".formatted(
                    c.person().fullName(), expected.similarity(), expected.score(), byScore));
            if (!byScore.contains(c.expectedTitle())) misses.add(c.person().fullName() + " by score");
            if (!bySimilarity.contains(c.expectedTitle())) misses.add(c.person().fullName() + " by similarity");
        }
        System.out.println(report);
        assertThat(misses).as("people whose own kind of work isn't in their top three").isEmpty();
    }

    private static SeekerSummary person(String name, String occupation, String... skills) {
        return Personas.seeker(name, occupation, List.of(skills), 3, 15_000, Set.of(WorkShift.DAY), null, null);
    }

    private static JobSummary post(String occupation, String titleBn, String titleEn, String skill) {
        return Personas.job(occupation, titleBn, titleEn, List.of(skill), null, List.of(), 16_000, WorkShift.DAY,
                null, null);
    }

    /** GEMINI_API_KEY from the environment, else from the project's .env (as the app reads it). Never printed. */
    private static String key() throws IOException {
        String fromEnvironment = System.getenv("GEMINI_API_KEY");
        if (fromEnvironment != null && !fromEnvironment.isBlank()) return fromEnvironment.strip();
        Path file = Path.of(".env");
        if (!Files.exists(file)) return null;
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            properties.load(reader);
        }
        String value = properties.getProperty("GEMINI_API_KEY");
        return value == null ? null : value.strip();
    }
}
