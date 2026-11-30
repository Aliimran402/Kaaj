package app.kaaj.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import app.kaaj.shared.DocumentCode.LicenceClass;
import org.junit.jupiter.api.Test;

class DocumentCodeTest {
    static final DocumentCode PRO_LIGHT = DocumentCode.licence(LicenceClass.LIGHT, true);
    static final DocumentCode LIGHT = DocumentCode.licence(LicenceClass.LIGHT, false);
    static final DocumentCode PRO_HEAVY = DocumentCode.licence(LicenceClass.HEAVY, true);
    static final DocumentCode MEDIUM = DocumentCode.licence(LicenceClass.MEDIUM, false);
    static final DocumentCode MOTORCYCLE = DocumentCode.licence(LicenceClass.MOTORCYCLE, false);

    @Test
    void licencesAndCertificatesHaveOneWayOfWritingThem() {
        assertThat(PRO_LIGHT.value()).isEqualTo("DRIVING_PRO_LIGHT");
        assertThat(DocumentCode.licence(LicenceClass.THREE_WHEELER, false).value()).isEqualTo("DRIVING_THREE_WHEELER");
        assertThat(DocumentCode.certificate("ac-technician").value()).isEqualTo("CERT:ac-technician");

        assertThat(DocumentCode.parse("DRIVING_PRO_LIGHT")).contains(PRO_LIGHT);
        assertThat(PRO_LIGHT.licenceClass()).contains(LicenceClass.LIGHT);
        assertThat(PRO_LIGHT.professional()).isTrue();
        assertThat(LIGHT.professional()).isFalse();
        assertThat(DocumentCode.certificate("welder").trade()).contains("welder");
        assertThat(PRO_LIGHT.trade()).isEmpty();

        for (String wrong : new String[] {"DRIVING_PRO_BOAT", "CERT:Welder", "CERT:", "driving_pro_light", "", null}) {
            assertThat(DocumentCode.parse(wrong)).as(String.valueOf(wrong)).isEmpty();
        }
        assertThatThrownBy(() -> new DocumentCode("CERT:no spaces")).isInstanceOf(IllegalArgumentException.class);
        assertThat(DocumentCode.licenceCodes()).hasSize(10).contains(PRO_HEAVY, MOTORCYCLE);
    }

    @Test
    void aHigherClassAndAProfessionalLicenceMeetLowerRequirements() {
        assertThat(PRO_LIGHT.satisfies(PRO_LIGHT)).isTrue();
        assertThat(PRO_LIGHT.satisfies(LIGHT)).as("professional meets non-professional").isTrue();
        assertThat(LIGHT.satisfies(PRO_LIGHT)).as("non-professional doesn't meet professional").isFalse();
        assertThat(PRO_HEAVY.satisfies(PRO_LIGHT)).as("heavy covers light").isTrue();
        assertThat(PRO_HEAVY.satisfies(MEDIUM)).as("heavy covers medium").isTrue();
        assertThat(MEDIUM.satisfies(LIGHT)).as("medium covers light").isTrue();
        assertThat(LIGHT.satisfies(MEDIUM)).as("light doesn't cover medium").isFalse();
        assertThat(PRO_HEAVY.satisfies(MOTORCYCLE)).as("a car licence isn't a motorcycle licence").isFalse();
        assertThat(DocumentCode.certificate("welder").satisfies(DocumentCode.certificate("welder"))).isTrue();
        assertThat(DocumentCode.certificate("welder").satisfies(DocumentCode.certificate("electrician"))).isFalse();
        assertThat(DocumentCode.certificate("driver").satisfies(LIGHT)).isFalse();

        assertThat(DocumentCode.anySatisfies(List.of(MOTORCYCLE, PRO_HEAVY), LIGHT)).isTrue();
        assertThat(DocumentCode.anySatisfies(List.of(MOTORCYCLE), LIGHT)).isFalse();
    }
}
