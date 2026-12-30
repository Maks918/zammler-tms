package kz.tms.common;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class PhoneNormalizerTest {

    @ParameterizedTest
    @ValueSource(strings = {
            "+77771234567", "77771234567", "87771234567", "8 777 123 45 67", "+7 (777) 123-45-67",
            " 8(777)123-45-67 ", "+7\u00A0777\u00A0123\u00A045\u00A067"})
    void phoneIsNormalized(String input) {
        assertThat(PhoneNormalizer.normalize(input)).contains("+77771234567");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            " ", "7771234567", "+7777123456", "+777712345678", "+87771234567", "97771234567", "+17771234567",
            "8777123456a", "8 777 123 45 67 доб. 1", "7+7771234567", "٨٧٧٧١٢٣٤٥٦٧"})
    void otherInputIsRejected(String input) {
        assertThat(PhoneNormalizer.normalize(input)).isEmpty();
    }
}
