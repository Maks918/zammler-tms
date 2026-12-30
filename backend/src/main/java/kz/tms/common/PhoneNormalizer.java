package kz.tms.common;

import java.util.Optional;
import java.util.regex.Pattern;

/** Brings phones typed by people, like 8 777 123 45 67, to +77771234567. */
public final class PhoneNormalizer {

    private static final Pattern SEPARATORS = Pattern.compile("[\\s\\u00A0()\\-]");
    private static final Pattern PHONE = Pattern.compile("(?:\\+7|7|8)(\\d{10})");

    private PhoneNormalizer() {
    }

    /** Empty if this is not a phone: +7, 7 or 8 followed by 10 digits. */
    public static Optional<String> normalize(String input) {
        if (input == null) {
            return Optional.empty();
        }
        var matcher = PHONE.matcher(removeSeparators(input));
        return matcher.matches() ? Optional.of("+7" + matcher.group(1)) : Optional.empty();
    }

    public static String removeSeparators(String input) {
        return SEPARATORS.matcher(input).replaceAll("");
    }
}
