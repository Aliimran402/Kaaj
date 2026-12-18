package app.kaaj.trust.internal;

import java.util.List;
import java.util.Optional;

/** The provider proposes evidence only. It cannot choose a risk level or take action. */
interface OfferReader {
    enum Reason { UPFRONT, COST, CREDENTIALS, EASY_MONEY, PRESSURE, OFF_PLATFORM, OVERSEAS }

    record Evidence(Reason reason, String quote) {}
    record Reading(List<Evidence> findings) {}

    boolean enabled();
    Optional<Reading> read(String redacted);
}
