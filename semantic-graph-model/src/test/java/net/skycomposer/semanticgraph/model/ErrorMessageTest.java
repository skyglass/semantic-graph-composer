package net.skycomposer.semanticgraph.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ErrorMessageTest {
    // [utest -> dsn~errors-with-codes-and-mitigations~1]
    @ParameterizedTest
    @ValueSource(strings = { "E-SGR-MOD-1", "W-SGR-HIB-1", "E-SGR-PROC-10" })
    void writesTheCodeWhatHappenedAndTheMitigation(final String code) {
        assertThat(ErrorMessage.of(code, "It broke.", "Fix it.")).isEqualTo(code + ": It broke. Mitigation: Fix it.");
    }

    // [utest -> dsn~errors-with-codes-and-mitigations~1]
    @ParameterizedTest
    @ValueSource(strings = { "E-SGC-94", "W-SGC-96", "E-SGR-1", "E-SGR-MOD-0", "E-SGR-mod-1", "X-SGR-MOD-1" })
    void refusesACodeThatIsNotTheLibrarys(final String code) {
        assertThatThrownBy(() -> ErrorMessage.of(code, "It broke.", "Fix it."))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ADR-15");
    }
}
