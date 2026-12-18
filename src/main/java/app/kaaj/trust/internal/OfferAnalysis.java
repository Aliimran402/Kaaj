package app.kaaj.trust.internal;

import static app.kaaj.trust.internal.OfferReader.Reason.*;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import app.kaaj.shared.ScamPatterns;
import app.kaaj.trust.internal.OfferReader.Evidence;
import app.kaaj.trust.internal.OfferReader.Reason;

/** A quoted signal is advice for a worker. It never triggers a moderation decision. */
final class OfferAnalysis {
    enum Risk { HIGH, MEDIUM, LOW, UNCLEAR }
    enum Answer { I_PAY, COMPANY_PAYS, UNSURE }
    record Result(Risk risk, boolean aiUsed, List<Evidence> evidence, String example,
                  boolean askPayment, Answer answer) {}

    private static final Pattern COST_WORD = pattern(
            "কিট|ইউনিফর্ম|আইডি কার্ড|প্রশিক্ষণ|জামানত|ফি\\b|চার্জ|খরচ|"
            + "\\b(?:kit|uniform|id card|fees?|training|charges?|costs?|deposit|jamanot|khoroch|"
            + "(?:equipment|materials?|supplies|uniform|kit) contribution)\\b");
    private static final Pattern AMOUNT = pattern("টাকা|৳|\\b(?:tk|taka|bdt|pay|payment|costs?)\\b|[0-9]{2,}");
    private static final Pattern PERSONAL_CHANNEL = pattern(
            "(?:whats ?app|telegram|viber|imo)\\s+only|only (?:via |on )?(?:whats ?app|telegram|viber|imo)"
            + "|শুধু (?:হোয়াটসঅ্যাপ|টেলিগ্রাম|ইমো)");
    private static final Pattern SENTENCE = pattern("[।!?;]|,(?!\\d)|(?<!\\btk)\\.(?!\\d)|\\s+(?:but|তবে|কিন্তু)\\s+");
    private static final Pattern REMOTE_ONLY = pattern("work from home|job from home|ঘরে বসে|ghore bose");
    private static final Pattern DOCUMENT_COUNT = pattern(
            "\\b(?:send|transfer) (?:us )?\\d+ (?:passport[- ](?:size )?)?"
            + "(?:photos?|pictures?|copies|references?|documents?|certificates?|samples?|cvs?)\\b");
    private static final Pattern EXEMPT = pattern(
            "\\b(?:(?:no|without|zero) (?:\\w+ ){0,2}(?:fees?|charges?|payment|deposit|cost)|free|waived|"
            + "(?:company|employer|we) (?:will )?(?:pays?|covers?|sends? (?:tk|bdt|money|wages|salary))"
            + "|not required|lagbe na|dite hobe na|nei)\\b"
            + "|নেই|লাগবে না|দিতে হবে না|বিনামূল্যে|ফ্রি|(?:কোম্পানি|প্রতিষ্ঠান).{0,25}(?:দেবে|বহন করবে)");
    private static final Pattern PRECAUTION = pattern(
            "\\b(?:do not|never|don't|don’t) (?:ask (?:you |applicants )?to )?"
            + "(?:share|send|give|pay|transfer|provide|forward|buy|top[ -]up|recharge|load)\\b"
            + "|(?:পাঠাবেন|দেবেন|জানাবেন|নেবে|নেবেন|নেওয়া হবে|সংগ্রহ করবে) না");
    private static final Pattern DEMAND = pattern(
            "\\b(?:send|transfer|pay|submit|pathan|dite hobe|pathate hobe)\\b|পাঠান|পাঠাতে হবে|জমা দিন|দিতে হবে");
    private static final Pattern DIRECT = pattern(
            "\\b(?:you must pay|pay us|send money|pay before|pay for (?:the |your )?(?:kit|uniform)|"
            + "(?:top[ -]up|recharge|load) (?:the |your )?(?:(?:hiring )?(?:recruiter|agent|supervisor|employer|company)['’]s|our|my) (?:mobile )?wallet|"
            + "taka (?:pathan|pathiye|diben)|age taka|buy (?:an? |our |the )?(?:starter kit|gift card|voucher)|"
            + "(?:activation|deposit|fee|charge|kit|uniform).{0,45}?(?:must be paid|payable) (?:before|upfront|in advance))\\b"
            + "|(?:আগে|জন্য).{0,45}?(?:আপনার|কর্মীর|প্রার্থীর|প্রার্থীদের) কাছ থেকে .{0,35}?(?:টাকা|ফি) (?:নেবেন|নেবে|নেওয়া হবে|সংগ্রহ করবে)"
            + "|টাকা (?:পাঠান|পাঠাতে হবে|দিন|দিতে হবে)|অগ্রিম পাঠান|আগে টাকা পাঠা");
    private static final Pattern SECRETS = pattern(
            "\\b(?:send|share|provide|give|forward|pathan|din)\\b.{0,35}\\b"
            + "(?:otp|pin|(?:one[- ]time )?password|(?:verification|security|login|redemption|one[- ]time) code)\\b"
            + "|(?:ওটিপি|পিন|পাসওয়ার্ড|(?:গোপন|যাচাই|ভেরিফিকেশন|নিরাপত্তা) কোড|\\b(?:otp|pin|password)\\b)"
            + ".{0,30}(?:পাঠান|দিন|জানান|pathan|din\\b)");
    private static final Pattern END_PUNCTUATION = pattern("[।.!?,;]+$");
    private static final Pattern URGENCY = pattern(
            "আজই|আজকের মধ্যে|এখনই|\\btoday only\\b|\\b(?:pay|send) (?:now|today|immediately)\\b|\\bajkei\\b"
            + "|\\bconfirm (?:now|immediately|today(?! (?:if|whether) you (?:can attend|are available)))\\b");

    private OfferAnalysis() {}

    static Result assess(String text, Answer answer, Optional<OfferReader.Reading> reading, String example) {
        Map<Reason, String> signals = new EnumMap<>(Reason.class);
        String normal = ScamPatterns.normalise(text);
        for (ScamPatterns.Hit hit : ScamPatterns.find(text)) {
            Reason reason = switch (hit.kind()) {
                case EASY_MONEY -> EASY_MONEY;
                case OVERSEAS_NO_LICENCE -> OVERSEAS;
                case MONEY_REQUEST, CONTACT, UNFAIR_REQUIREMENT -> null;
            };
            if (reason == null || signals.containsKey(reason)) continue;
            if (reason == EASY_MONEY && REMOTE_ONLY.matcher(hit.quote()).matches()) continue;
            int start = normal.indexOf(hit.quote());
            if (start >= 0) signals.put(reason, text.substring(start, start + hit.quote().length()));
        }

        // Keep negations local. "No application fee. Send money for a uniform." still needs a warning.
        String[] clauses = SENTENCE.split(text);
        for (String clause : clauses) {
            String phrase = clause.strip();
            if (phrase.isEmpty()) continue;
            // OCR wraps sentences. Match with one space per line break, then quote the original characters.
            scan(signals, phrase);
            if (phrase.contains("\n") && EXEMPT.matcher(phrase).find()) {
                for (String line : phrase.split("\n")) scan(signals, line.strip());
            }
        }

        // A model-suggested signal needs an exact passage in the confirmed text. It may not erase rules.
        reading.ifPresent(result -> {
            for (Evidence e : result.findings()) {
                if (e == null || e.reason() == null || e.quote() == null) continue;
                String quote = Normalizer.normalize(e.quote().strip(), Normalizer.Form.NFC);
                if (quote.length() < 3 || quote.length() > 180 || !text.contains(quote)) continue;
                if (e.reason() == CREDENTIALS || e.reason() == UPFRONT || e.reason() == COST) {
                    // Splitting the original removes sentence endings. Keep the submitted quote intact for highlighting.
                    String body = END_PUNCTUATION.matcher(quote).replaceFirst("").strip();
                    boolean supported = body.length() >= 3 && Arrays.stream(clauses).anyMatch(c -> c.contains(body)
                            && !PRECAUTION.matcher(c).find() && (e.reason() == CREDENTIALS || !EXEMPT.matcher(c).find()));
                    if (!supported) continue;
                }
                if (e.reason() == UPFRONT || e.reason() == COST) {
                    // A model alone cannot establish who is paying.
                    signals.putIfAbsent(COST, quote);
                } else {
                    signals.putIfAbsent(e.reason(), quote);
                }
            }
        });

        boolean direct = signals.containsKey(UPFRONT);
        if (direct || signals.containsKey(CREDENTIALS)) signals.remove(COST);
        boolean ambiguous = signals.containsKey(COST);
        // A worker's confirmation is still evidence if a second model call is unavailable.
        Answer accepted = ambiguous || (answer == Answer.I_PAY && !direct) ? answer : null;
        if (accepted == Answer.COMPANY_PAYS) signals.remove(COST);

        Risk risk;
        if (direct || accepted == Answer.I_PAY || signals.containsKey(CREDENTIALS)) {
            risk = Risk.HIGH;
        } else if (signals.containsKey(EASY_MONEY) || signals.containsKey(OVERSEAS)
                || (signals.containsKey(OFF_PLATFORM) && signals.containsKey(PRESSURE))) {
            risk = Risk.MEDIUM;
        } else if (signals.containsKey(COST) || text.codePoints().filter(Character::isLetter).count() < 12) {
            risk = Risk.UNCLEAR;
        } else if (signals.containsKey(OFF_PLATFORM) || signals.containsKey(PRESSURE)) {
            risk = Risk.MEDIUM;
        } else {
            risk = Risk.LOW;
        }
        List<Evidence> evidence = signals.entrySet().stream().map(e -> new Evidence(e.getKey(), e.getValue())).toList();
        return new Result(risk, reading.isPresent(), evidence, example, ambiguous && answer == null, accepted);
    }

    private static void scan(Map<Reason, String> signals, String original) {
        String phrase = original.replace('\n', ' ');
        if (phrase.isBlank() || PRECAUTION.matcher(phrase).find()) return;
        addMatch(signals, PRESSURE, original, URGENCY.matcher(phrase));
        addMatch(signals, OFF_PLATFORM, original, PERSONAL_CHANNEL.matcher(phrase));
        addMatch(signals, CREDENTIALS, original, SECRETS.matcher(phrase));
        if (EXEMPT.matcher(phrase).find()) return;
        addMatch(signals, UPFRONT, original, DIRECT.matcher(phrase));
        // A fee label alone does not tell us who pays. Ask before treating it as a demand.
        String plain = ScamPatterns.normalise(phrase);
        for (ScamPatterns.Hit hit : ScamPatterns.find(phrase)) {
            if (hit.kind() != ScamPatterns.Kind.MONEY_REQUEST) continue;
            int start = plain.indexOf(hit.quote());
            if (start < 0 || DOCUMENT_COUNT.matcher(plain).region(start, plain.length()).lookingAt()) continue;
            Reason reason = DEMAND.matcher(phrase).find() ? UPFRONT : COST;
            signals.putIfAbsent(reason, original.length() <= 180 ? original : original.substring(start, start + hit.quote().length()));
        }
        Matcher cost = COST_WORD.matcher(phrase);
        if (cost.find() && AMOUNT.matcher(plain).find()) {
            signals.putIfAbsent(COST, original.length() <= 180 ? original : cost.group());
        }
    }

    private static void addMatch(Map<Reason, String> signals, Reason reason, String text, Matcher match) {
        if (match.find()) signals.putIfAbsent(reason, text.substring(match.start(), match.end()));
    }

    private static Pattern pattern(String expression) {
        return Pattern.compile(Normalizer.normalize(expression, Normalizer.Form.NFC),
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CHARACTER_CLASS);
    }
}
