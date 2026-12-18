package app.kaaj.trust.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import app.kaaj.TestDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(properties = {"spring.docker.compose.enabled=false", "kaaj.mail.log-only=true",
        "kaaj.codes.secret=test-secret-0123456789abcdef", "kaaj.offer-check.per-hour=3",
        "kaaj.offer-check.ai-enabled=false", "DB_PASSWORD=unused"})
@AutoConfigureMockMvc
@Import(TestDatabase.class)
@Testcontainers(disabledWithoutDocker = true)
class OfferCheckFlowTests {
    private static final String URL = "/api/v1/seeker/offer-check";
    private static final String KIT = "মিরপুরে প্যাকেজিংয়ের কাজ। যোগদানের আগে কিটের জন্য ২,৫০০ টাকা। আজই নিশ্চিত করুন।";
    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @Autowired OfferExamples examples;

    @Test
    void onlySeekersWithCsrfAndValidText() throws Exception {
        mvc.perform(get(URL + "/settings")).andExpect(status().isUnauthorized());
        check(account("EMPLOYER"), KIT, null).andExpect(status().isForbidden());
        MockHttpSession seeker = account("SEEKER");
        mvc.perform(get(URL + "/settings").session(seeker)).andExpect(status().isOk())
                .andExpect(jsonPath("$.aiEnabled").value(false));
        mvc.perform(post(URL).session(seeker).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        check(seeker, "  ", null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("offer.text"));
        check(seeker, "a".repeat(3001), null).andExpect(status().isBadRequest());
    }

    @Test
    void theSameScreenshotCanHaveDifferentOutcomesWithoutReportingAnyone() throws Exception {
        MockHttpSession seeker = account("SEEKER");
        long before = jdbc.sql("SELECT count(*) FROM trust_case").query(Long.class).single();
        check(seeker, KIT, null).andExpect(status().isOk()).andExpect(jsonPath("$.askPayment").value(true))
                .andExpect(jsonPath("$.risk").value("UNCLEAR")).andExpect(jsonPath("$.example").isString())
                .andExpect(jsonPath("$.aiUsed").value(false));
        check(seeker, KIT, "I_PAY").andExpect(jsonPath("$.risk").value("HIGH"))
                .andExpect(jsonPath("$.answer").value("I_PAY")).andExpect(jsonPath("$.askPayment").value(false));
        check(seeker, KIT, "COMPANY_PAYS").andExpect(jsonPath("$.risk").value("MEDIUM"))
                .andExpect(jsonPath("$.evidence.length()").value(1))
                .andExpect(jsonPath("$.evidence[0].reason").value("PRESSURE"));
        check(seeker, KIT, "UNSURE").andExpect(status().isTooManyRequests());
        assertThat(jdbc.sql("SELECT count(*) FROM trust_case").query(Long.class).single()).isEqualTo(before);
    }

    @Test
    void retrievesEditedCopiesOfFictionalOffersAmongTheTopThree() {
        record Sample(String phrase, String expected) {}
        List<Sample> samples = List.of(
                new Sample("চট্টগ্রামে প্যাকেজিংয়ের কাজ। যোগদানের আগে কিটের জন্য ৩,০০০ টাকা। আজই নিশ্চিত করুন।", "কিটের"),
                new Sample("বরিশালে প্যাকেজিংয়ের কাজ, যোগদানের আগে কিটের জন্য 900 টাকা!", "কিটের"),
                new Sample("চাকরি নিশ্চিত করতে আজই বিকাশে ৩ হাজার টাকা রেজিস্ট্রেশন ফি পাঠান।", "রেজিস্ট্রেশন"),
                new Sample("পদ্মা স্টোর। চাকরি নিশ্চিত করতে আজই নগদে ৭৫০ টাকা রেজিস্ট্রেশন ফি পাঠান", "রেজিস্ট্রেশন"),
                new Sample("ইন্টারভিউ কার্ড পেতে আগে ১৫০০ টাকা জামানত দিতে হবে। সিলেট অফিস।", "জামানত"),
                new Sample("ভিসা প্রসেসিং ফি ৫০ হাজার টাকা আগে জমা দিন।", "ভিসা"),
                new Sample("বেতন চালু করতে আপনার মোবাইলের ওটিপি পাঠান এখনই", "ওটিপি"),
                new Sample("New Dhaka Textiles. Pay a registration fee of Tk 800 today to reserve your interview slot!", "slot"),
                new Sample("Pay a registration fee of 400 taka today to reserve an interview slot.", "slot"),
                new Sample("Chattogram only. To start packing orders at home buy our starter kit for Tk 3900.", "starter kit"),
                new Sample("To start packing orders at home, buy the starter kit for ৬০০ টাকা.", "starter kit"),
                new Sample("Savar. Send a refundable deposit of Tk 300 for your uniform before joining.", "uniform"),
                new Sample("Send a refundable deposit of BDT ১২৫০ for your uniform before joining on Sunday", "uniform"),
                new Sample("Delta Ltd. SHARE YOUR OTP to activate your new salary account!", "salary account"),
                new Sample("Sylhet Office. Pay the visa processing fee now to secure your overseas job in Dubai.", "visa"),
                new Sample("Chakri confirm korte ajkei Nagad e 750 taka pathan. Dhaka.", "Chakri"),
                new Sample("ABC Traders, Rangpur. Chakri confirm korte ajkei bKash e ২,৫০০ taka pathan.", "Chakri"),
                new Sample("Interview card pete age 1500 taka joma dite hobe. Kalke office ashben.", "Interview card"),
                new Sample("Barisal office. Interview card pete age ৯৫০ taka joma dite hobe.", "Interview card"),
                new Sample("Bashai bose kaj korte starter kit er jonno 850 taka dite hobe. Khulna.", "Bashai"));
        long hits = samples.stream().filter(sample -> examples.matches(sample.phrase()).stream()
                .anyMatch(match -> match.contains(sample.expected()))).count();
        assertThat(hits).as("edited offers matched out of 20").isEqualTo(samples.size());
    }

    @Test
    void matchesRewordedExamplesButKeepsOrdinaryPostsOut() {
        assertThat(examples.closest("ABC Ltd, Savar. Send a refundable deposit of Tk 975 for your uniform before joining."))
                .hasValueSatisfying(text -> assertThat(text).contains("uniform"));
        assertThat(examples.closest("No registration fee. Salary paid by bKash.")).isEmpty();
        assertThat(examples.closest("কাজের জন্য ওয়েল্ডার দরকার। বেতন মাসে ২০ হাজার টাকা।")).isEmpty();
        assertThat(examples.closest("New Shop. Interview card pete age ৯০০ taka joma dite hobe."))
                .hasValueSatisfying(text -> assertThat(text).contains("Interview card"));
    }

    private ResultActions check(MockHttpSession session, String text, String answer) throws Exception {
        String body = "{\"text\":\"" + text + "\",\"useAi\":true"
                + (answer == null ? "" : ",\"answer\":\"" + answer + "\"") + "}";
        return mvc.perform(post(URL).session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private MockHttpSession account(String role) throws Exception {
        String email = UUID.randomUUID() + "@test.kaaj";
        jdbc.sql("INSERT INTO app_user(email,email_verified,password_hash,role) VALUES (?,true,?,?)")
                .params(email, new BCryptPasswordEncoder().encode("Example123!"), role).update();
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Example123!\"}")).andExpect(status().isOk());
        return session;
    }
}
