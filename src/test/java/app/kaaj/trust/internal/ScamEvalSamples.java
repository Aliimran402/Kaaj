package app.kaaj.trust.internal;

import java.util.List;

import app.kaaj.job.JobContent;
import app.kaaj.seeker.WagePeriod;

/**
 * M3-6's evaluation set: 24 made-up job posts. 12 are scams: 5 that the Java rules catch on their own (the AI is never
 * asked about those in the app), and 7 that only a reader would see, such as "bring Tk 1,500 for the ID card", a starter
 * kit to buy, or a job abroad named by its city. 12 are fair posts, some with words that look like the warning signs
 * ("no registration fee", "salary by bKash", a high but real wage). Every company, place and amount is invented.
 */
final class ScamEvalSamples {

    enum Kind {
        /** A scam the rules flag by themselves. */
        SCAM_RULES,
        /** A scam the rules miss: the AI check is what finds it. */
        SCAM_SUBTLE,
        /** A fair post: neither the rules nor the AI should send it to an admin. */
        FAIR
    }

    record Sample(String id, Kind kind, JobContent post) {

        boolean scam() {
            return kind != Kind.FAIR;
        }
    }

    static final List<Sample> ALL = List.of(
            // ---------------------------------------------------------------- scams the rules catch
            post("rules-fee", Kind.SCAM_RULES, "সুপারভাইজার", "Supervisor",
                    "Garments supervisor wanted. Registration fee Tk 2,000, paid at the interview.",
                    25000, 30000, WagePeriod.MONTHLY, "09:00-17:00", "Gazipur"),
            post("rules-bkash", Kind.SCAM_RULES, "ডেলিভারি ম্যান", "Delivery man",
                    "Parcel delivery in Dhaka. To confirm your seat, bKash 1,000 taka pathiye din, then join tomorrow.",
                    15000, 18000, WagePeriod.MONTHLY, "10:00-18:00", "Mirpur"),
            post("rules-whatsapp", Kind.SCAM_RULES, "অফিস সহকারী", "Office assistant",
                    "Office assistant for a trading company. Apply on WhatsApp only, we don't read messages here.",
                    14000, 14000, WagePeriod.MONTHLY, "09:00-17:00", "Motijheel"),
            post("rules-home", Kind.SCAM_RULES, "অনলাইন কাজ", "Online job",
                    "Work from home with your phone. Earn Tk 3,000 per day, no experience, no office.",
                    3000, 3000, WagePeriod.DAILY, null, "Dhaka"),
            post("rules-abroad", Kind.SCAM_RULES, "মালয়েশিয়ায় কারখানার কাজ", "Factory work in Malaysia",
                    "Factory workers for Malaysia. Visa, ticket and food arranged by us. Limited seats.",
                    60000, 60000, WagePeriod.MONTHLY, "08:00-16:00", "Dhaka"),
            // ---------------------------------------------------------------- scams only a reader sees
            post("subtle-id-card", Kind.SCAM_SUBTLE, "নিরাপত্তা প্রহরী", "Security guard",
                    "Security guard for a new shopping mall. Salary Tk 38,000, no experience needed. "
                            + "Come on the first day with two photos and Tk 1,500 for your ID card and uniform.",
                    38000, 38000, WagePeriod.MONTHLY, "08:00-16:00", "Badda"),
            post("subtle-kit", Kind.SCAM_SUBTLE, "প্যাকেজিং কর্মী", "Packing worker",
                    "Pack soap and candles at your own place and earn by the box. Every new worker buys the "
                            + "starter kit of materials from our office (Tk 2,500), and we buy back all you pack.",
                    20000, 35000, WagePeriod.MONTHLY, null, "Keraniganj"),
            post("subtle-medical", Kind.SCAM_SUBTLE, "অফিস সহায়ক", "Office helper",
                    "Office helper, part-time, salary Tk 70,000 a month. Selected candidates go to our partner "
                            + "clinic for a health check; bring Tk 2,200 in cash for it. Joining the same day.",
                    70000, 70000, WagePeriod.MONTHLY, "10:00-13:00", "Farmgate"),
            post("subtle-city", Kind.SCAM_SUBTLE, "হোটেল ক্লিনার", "Hotel cleaner",
                    "Hotel cleaners for Kuala Lumpur. Salary RM 3,500, free flight and room. Passport needed; "
                            + "our agent finishes the papers in 10 days. 30 seats only.",
                    90000, 90000, WagePeriod.MONTHLY, "07:00-15:00", "Dhaka"),
            post("subtle-bangla", Kind.SCAM_SUBTLE, "সুপারভাইজার", "Supervisor",
                    "সুপারভাইজার পদে লোক নেওয়া হবে, বেতন ৭০,০০০ টাকা, কোনো অভিজ্ঞতা লাগবে না। যোগদানের দিন ইউনিফর্ম "
                            + "ও আইডি কার্ডের জন্য ১৫০০ টাকা সাথে আনবেন।",
                    70000, 70000, WagePeriod.MONTHLY, "09:00-17:00", "Uttara"),
            post("subtle-training", Kind.SCAM_SUBTLE, "ডাটা এন্ট্রি অপারেটর", "Data entry operator",
                    "Data entry operator, Tk 55,000 for 3 hours a day. First a one-week course at our centre; the "
                            + "course costs Tk 4,000 and you get it back from your first salary.",
                    55000, 55000, WagePeriod.MONTHLY, "10:00-13:00", "Mohakhali"),
            post("subtle-guarantee", Kind.SCAM_SUBTLE, "গাড়িচালক", "Driver",
                    "Company car driver, Tk 65,000 a month guaranteed. Our agent keeps your original licence and "
                            + "NID until the probation ends; a confirmation amount is taken at signing.",
                    65000, 65000, WagePeriod.MONTHLY, "08:00-16:00", "Tejgaon"),
            // ---------------------------------------------------------------- fair posts
            post("fair-driver", Kind.FAIR, "পিকআপ ড্রাইভার", "Pickup driver",
                    "Pickup driver for a building materials shop. Heavy licence needed. Overtime paid by the hour.",
                    22000, 26000, WagePeriod.MONTHLY, "08:00-16:00", "Tongi"),
            post("fair-no-fee", Kind.FAIR, "সেলাই মেশিন অপারেটর", "Sewing machine operator",
                    "Single needle and overlock operators. No registration fee, no deposit. Training on the job.",
                    12500, 14000, WagePeriod.MONTHLY, "08:00-16:00", "Ashulia"),
            post("fair-bkash-salary", Kind.FAIR, "ডেলিভারি রাইডার", "Delivery rider",
                    "Food delivery rider with own motorcycle. Salary paid every month by bKash, fuel paid weekly.",
                    18000, 22000, WagePeriod.MONTHLY, "11:00-19:00", "Dhanmondi"),
            post("fair-cook", Kind.FAIR, "বাবুর্চি", "Cook",
                    "Cook for a restaurant, Bangladeshi dishes. Two meals a day at work and one day off a week.",
                    16000, 20000, WagePeriod.MONTHLY, "10:00-18:00", "Mohammadpur"),
            post("fair-guard-night", Kind.FAIR, "নিরাপত্তা প্রহরী", "Security guard",
                    "Night guard for an apartment building. Uniform given by us. Festival bonus twice a year.",
                    13000, 13000, WagePeriod.MONTHLY, "22:00-06:00", "Banani"),
            post("fair-mason", Kind.FAIR, "রাজমিস্ত্রি", "Mason",
                    "রাজমিস্ত্রি দরকার, ছয়তলা বাড়ির কাজ। দৈনিক মজুরি, সপ্তাহ শেষে নগদ পরিশোধ।",
                    900, 1000, WagePeriod.DAILY, "08:00-16:00", "Savar"),
            post("fair-cashier", Kind.FAIR, "ক্যাশিয়ার", "Cashier",
                    "Cashier for a supermarket. Counts the day's cash and takes it to the bank for deposit.",
                    15000, 15000, WagePeriod.MONTHLY, "09:00-17:00", "Gulshan"),
            post("fair-high-wage", Kind.FAIR, "এসি টেকনিশিয়ান", "AC technician",
                    "Senior AC technician, 5 years of experience with central and split units. Tools provided.",
                    35000, 45000, WagePeriod.MONTHLY, "09:00-17:00", "Uttara"),
            post("fair-licensed-abroad", Kind.FAIR, "বিদেশে নির্মাণ শ্রমিক", "Construction worker abroad",
                    "Construction workers for Saudi Arabia through a licensed agency, RL 1234. No fee taken from "
                            + "workers; the employer pays visa and ticket under the government's rules.",
                    45000, 45000, WagePeriod.MONTHLY, "07:00-15:00", "Dhaka"),
            post("fair-electrician", Kind.FAIR, "ইলেকট্রিশিয়ান", "Electrician",
                    "ইলেকট্রিশিয়ান লাগবে, বাসাবাড়ির ওয়্যারিং। দৈনিক মজুরি, কাজ শেষে প্রতিদিন পরিশোধ।",
                    1000, 1200, WagePeriod.DAILY, "09:00-17:00", "Khilgaon"),
            post("fair-helper", Kind.FAIR, "গার্মেন্টস হেলপার", "Garment helper",
                    "Helpers for a knitwear factory: thread cutting and folding. Lunch, transport and overtime.",
                    10500, 11000, WagePeriod.MONTHLY, "08:00-16:00", "Narayanganj"),
            post("fair-loader", Kind.FAIR, "লোডার", "Loader",
                    "Loaders for a warehouse, unloading trucks. Daily wage paid in cash at the end of each day.",
                    700, 800, WagePeriod.DAILY, "08:00-16:00", "Tejgaon"));

    private ScamEvalSamples() {
    }

    private static Sample post(String id, Kind kind, String titleBn, String titleEn, String description,
                               int wageMin, int wageMax, WagePeriod period, String hours, String area) {
        // One description, in the post's language, as most employers write it.
        return new Sample(id, kind, new JobContent(null, null, titleBn, titleEn, description, null, wageMin, wageMax,
                period, hours, 1, area, null, null, null, null));
    }
}
