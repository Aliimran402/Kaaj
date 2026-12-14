package app.kaaj.credential.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import app.kaaj.credential.DocumentType;
import org.junit.jupiter.api.Test;

/** The small rules the verifier builds on: number formats, licence classes, certificate trades. */
class CredentialRulesTest {
    final TradeMatcher trades = new TradeMatcher(Samples.taxonomy());

    @Test
    void numbersAreWrittenOneWayThenChecked() {
        assertThat(NumberFormats.normalize(" pva 0123456 00001 ")).isEqualTo("PVA012345600001");
        assertThat(NumberFormats.normalize("ডিকে")).isEqualTo("ডিকে");
        assertThat(NumberFormats.normalize("PVA০১২৩৪৫৬০০০০১")).as("Bangla digits").isEqualTo("PVA012345600001");
        assertThat(NumberFormats.normalize("  ")).isNull();


        assertThat(NumberFormats.valid("PVA-2023-004512")).isTrue();
        assertThat(NumberFormats.valid("PVA/123456")).isTrue();
        assertThat(NumberFormats.valid("AB1")).as("too short").isFalse();
        assertThat(NumberFormats.valid("AB--12")).isFalse();
        assertThat(NumberFormats.key("PVA-2023/004512")).isEqualTo("PVA2023004512");
    }

    @Test
    void aCertificatesTradeIsMatchedToAnOccupation() {
        assertThat(trades.occupationFor("Electrical Installation and Maintenance")).contains("electrician");
        assertThat(trades.occupationFor("Welding (SMAW) Level 2")).contains("welder");
        assertThat(trades.occupationFor("Driving")).contains("driver");
        assertThat(trades.occupationFor("Refrigeration and Air Conditioning")).contains("ac-technician");
        assertThat(trades.occupationFor("Automotive Mechanic")).contains("motor-mechanic");
        assertThat(trades.occupationFor("Sewing Machine Operation")).contains("sewing-operator");
        assertThat(trades.occupationFor("Plumbing and Pipe Fitting")).contains("plumber");
        assertThat(trades.occupationFor("ওয়েল্ডিং")).as("in Bangla").contains("welder");
        assertThat(trades.occupationFor("Advanced Origami")).isEmpty();
        assertThat(trades.occupationFor("Training Certificate")).as("no trade in it").isEmpty();
        assertThat(trades.occupationFor(null)).isEmpty();
    }
}
