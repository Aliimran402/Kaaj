package app.kaaj.trust.internal;

import static app.kaaj.trust.internal.OfferAnalysis.Risk.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class OfferAnalysisTest {
    @Test
    void upfrontPaymentIsDifferentFromReceivingWages() {
        assertThat(risk("No registration fee. Salary paid by bKash.")).isEqualTo(LOW);
        assertThat(risk("No application fee. Send money for a uniform.")).isEqualTo(HIGH);
        assertThat(risk("চাকরি নিশ্চিত করতে বিকাশে ৫০০ টাকা পাঠান।")).isEqualTo(HIGH);
        assertThat(risk("Chakri confirm korte age 900 taka pathan.")).isEqualTo(HIGH);
        assertThat(risk("Share your OTP to activate your salary account")).isEqualTo(HIGH);
        assertThat(risk("Never share your OTP with a recruiter.")).isEqualTo(LOW);
        assertThat(risk("Job?")).isEqualTo(UNCLEAR);
    }

    @Test
    void collectingMoneyBeforeWorkAndFundingARecruiterWalletArePaymentDemands() {
        assertThat(risk("যোগদানের আগে প্রার্থীর কাছ থেকে ৬৫০ টাকা নেওয়া হবে।")).isEqualTo(HIGH);
        assertThat(risk("যোগদানের আগে প্রার্থীর কাছ থেকে কোনো টাকা নেওয়া হবে না।")).isEqualTo(LOW);
        assertThat(risk("Recharge the recruiter’s mobile wallet to get your applicant ID.")).isEqualTo(HIGH);
        assertThat(risk("Never top up the agent's wallet to get a job.")).isEqualTo(LOW);
        assertThat(risk("Cashiers help customers top up their own wallets at the counter.")).isEqualTo(LOW);
    }

    @Test
    void distinguishesDocumentsAndRoutineSchedulingFromPaymentOrPressure() {
        assertThat(risk("Send 4 copies of your CV.")).isEqualTo(LOW);
        assertThat(risk("Send 2 passport photos and a certificate.")).isEqualTo(LOW);
        assertThat(risk("We never ask you to send money to a recruiter.")).isEqualTo(LOW);
        assertThat(risk("Work from home as a bookkeeper.")).isEqualTo(LOW);
        assertThat(risk("Confirm today whether you can attend the meeting.")).isEqualTo(LOW);
        assertThat(risk("Confirm today or lose your interview slot.")).isEqualTo(MEDIUM);
        assertThat(risk("Pay a joining fee before we send the contract.")).isEqualTo(HIGH);
        assertThat(risk("An activation charge of Tk 950 is payable before your training.")).isEqualTo(HIGH);
        assertThat(risk("Buy a gift card and forward the redemption code.")).isEqualTo(HIGH);
        var text = "জামানতের জন্য ৯০০ টাকা দিতে\nহবে।";
        var assessment = OfferAnalysis.assess(text, null, Optional.empty(), null);
        assertThat(assessment.risk()).isEqualTo(HIGH);
        assertThat(assessment.evidence()).allSatisfy(item -> assertThat(text).contains(item.quote()));
    }

    @Test
    void acceptsSentenceEndingsWithoutTrustingAQuoteThatOmitsANegation() {
        var reading = new OfferReader.Reading(List.of(
                new OfferReader.Evidence(OfferReader.Reason.COST, "Badge levy Tk 325.")));
        var offer = OfferAnalysis.assess("New vacancy! Badge levy Tk 325.", null, Optional.of(reading), null);
        assertThat(offer.askPayment()).isTrue();
        assertThat(offer.evidence()).extracting(OfferReader.Evidence::quote).containsExactly("Badge levy Tk 325.");
        assertThat(risk("Equipment contribution of Tk 750, paid by arrangement.")).isEqualTo(UNCLEAR);
        assertThat(risk("Forward your one-time password to receive your salary.")).isEqualTo(HIGH);
        assertThat(risk("We never ask you to forward a verification code.")).isEqualTo(LOW);
        assertThat(risk("গোপন কোডটি নিয়োগকারীকে জানিয়ে দিন।")).isEqualTo(HIGH);
        assertThat(risk("গোপন কোডটি কাউকে দেবেন না।")).isEqualTo(LOW);
    }

    @Test
    void namedFeesNeedContextAndNegatedInstructionsCannotBecomeWarnings() {
        assertThat(risk("Registration fee Tk 950.")).isEqualTo(UNCLEAR);
        assertThat(risk("Employer covers the registration fee.")).isEqualTo(LOW);
        assertThat(risk("Pay the registration fee to reserve a place.")).isEqualTo(HIGH);
        assertThat(risk("No experience needed, send Tk 600 before joining.")).isEqualTo(HIGH);
        assertThat(risk("No fees\nSend Tk 500 to reserve a slot.")).isEqualTo(HIGH);
        assertThat(risk("No registration fee, share your OTP with the agent.")).isEqualTo(HIGH);
        assertThat(risk("কোম্পানি প্রশিক্ষণ ফি দেবে। আপনাকে টাকা দিতে হবে না।")).isEqualTo(LOW);
        var misleading = new OfferReader.Reading(List.of(
                new OfferReader.Evidence(OfferReader.Reason.UPFRONT, "registration fee"),
                new OfferReader.Evidence(OfferReader.Reason.CREDENTIALS, "share your OTP")));
        var result = OfferAnalysis.assess("No registration fee. Never share your OTP.", null, Optional.of(misleading), null);
        assertThat(result.risk()).isEqualTo(LOW);
        assertThat(result.evidence()).isEmpty();
    }

    @Test
    void clarificationResolvesOnlyAnAmbiguousCost() {
        var unsure = OfferAnalysis.assess("Uniform cost Tk 650", OfferAnalysis.Answer.UNSURE, Optional.empty(), null);
        assertThat(unsure.risk()).isEqualTo(UNCLEAR);
        assertThat(unsure.askPayment()).isFalse();
        var company = OfferAnalysis.assess("Uniform cost Tk 650", OfferAnalysis.Answer.COMPANY_PAYS, Optional.empty(), null);
        assertThat(company.risk()).isEqualTo(LOW);
        assertThat(company.evidence()).isEmpty();
        var direct = OfferAnalysis.assess("Send Tk 200 now.", OfferAnalysis.Answer.COMPANY_PAYS, Optional.empty(), null);
        assertThat(direct.risk()).isEqualTo(HIGH);
        assertThat(direct.answer()).isNull();
    }

    @Test
    void modelGetsRedactedTextOnlyWithConsentAndCannotInventQuotes() {
        OfferReader reader = mock(OfferReader.class);
        OfferExamples examples = mock(OfferExamples.class);
        var service = new OfferCheckService(examples, reader, 10);
        String text = "Apply today for tailoring. ০১৭১২৩৪৫৬৭৮ x@example.org https://example.org/x PIN: 9384";
        UUID user = UUID.randomUUID();
        service.check(user, text, null, false);
        verifyNoInteractions(reader);
        when(reader.enabled()).thenReturn(true);
        when(reader.read(anyString())).thenAnswer(invocation -> {
            String input = invocation.getArgument(0);
            assertThat(input).doesNotContain("০১৭", "example", "https", "9384");
            return Optional.of(new OfferReader.Reading(List.of(
                    new OfferReader.Evidence(OfferReader.Reason.CREDENTIALS, "Made up quote"),
                    new OfferReader.Evidence(OfferReader.Reason.PRESSURE, "Apply today"))));
        });
        var result = service.check(user, text, null, true);
        assertThat(result.aiUsed()).isTrue();
        assertThat(result.risk()).isEqualTo(MEDIUM);
        assertThat(result.evidence()).extracting(OfferReader.Evidence::quote).containsExactly("Apply today");
        doReturn(Optional.empty()).when(reader).read(anyString());
        assertThat(service.check(user, "Pay Tk 100 to apply.", null, true).risk()).isEqualTo(HIGH);
        var confirmed = service.check(user, "Materials contribution.", OfferAnalysis.Answer.I_PAY, true);
        assertThat(confirmed.risk()).isEqualTo(HIGH);
        assertThat(confirmed.answer()).isEqualTo(OfferAnalysis.Answer.I_PAY);
    }

    private static OfferAnalysis.Risk risk(String text) {
        return OfferAnalysis.assess(text, null, Optional.empty(), null).risk();
    }
}
