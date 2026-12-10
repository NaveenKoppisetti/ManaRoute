package com.manaroute.admin;

import com.manaroute.common.api.ApiFailure;
import org.junit.jupiter.api.Test;
import org.springframework.util.LinkedMultiValueMap;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminInputTest {

    @Test
    void decimalBoundsAndUnicodeReasonValidationAreExact() {
        assertThat(AdminInput.revision("0")).isZero();
        assertThat(AdminInput.id("9007199254740993")).isEqualTo(9007199254740993L);
        assertThat(AdminInput.revision(Long.toString(Long.MAX_VALUE))).isEqualTo(Long.MAX_VALUE);
        for (String invalid : new String[] {null, "", "00", "-1", "+1", " 1", "1e2", "1.0", "１",
                "9223372036854775808"}) {
            assertThatThrownBy(() -> AdminInput.revision(invalid)).isInstanceOf(ApiFailure.class);
        }
        assertThatThrownBy(() -> AdminInput.id("0")).isInstanceOf(ApiFailure.class);
        String unicode = "🛺".repeat(300);
        assertThat(AdminInput.reason(unicode)).isEqualTo(unicode);
        for (String invalid : new String[] {null, " \t", "\0", "\ud800", unicode + "a"}) {
            assertThatThrownBy(() -> AdminInput.reason(invalid)).isInstanceOf(ApiFailure.class);
        }
    }

    @Test
    void rejectsPageOffsetsOutsideTheRepositoryRange() {
        var query = new LinkedMultiValueMap<String, String>();
        query.add("page", Integer.toString(Integer.MAX_VALUE));
        query.add("size", "1");
        assertThat(AdminInput.page(query, Set.of()).getOffset()).isEqualTo(Integer.MAX_VALUE);
        query.set("size", "2");
        assertThatThrownBy(() -> AdminInput.page(query, Set.of())).isInstanceOf(ApiFailure.class);
        query.set("size", "1");
        query.add("sort", "id,desc");
        assertThatThrownBy(() -> AdminInput.page(query, Set.of())).isInstanceOf(ApiFailure.class);
    }
}
