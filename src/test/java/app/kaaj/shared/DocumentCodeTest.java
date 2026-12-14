package app.kaaj.shared;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class DocumentCodeTest {
    @Test
    void onlyTradeCertificatesCanMeetDocumentRequirements() {
        var welding = DocumentCode.certificate("welder");
        assertThat(DocumentCode.parse("CERT:welder")).contains(welding);
        assertThat(DocumentCode.parse("DRIVING_PRO_LIGHT")).isEmpty();
        assertThat(DocumentCode.parse("CERT:")).isEmpty();
        assertThat(DocumentCode.anySatisfies(List.of(welding), welding)).isTrue();
        assertThat(DocumentCode.anySatisfies(List.of(welding), DocumentCode.certificate("cook"))).isFalse();
    }
}
