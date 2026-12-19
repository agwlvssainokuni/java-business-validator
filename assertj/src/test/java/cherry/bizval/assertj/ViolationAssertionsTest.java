/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package cherry.bizval.assertj;

import static cherry.bizval.assertj.ViolationAssertions.assertThatViolation;
import static cherry.bizval.assertj.ViolationAssertions.assertThatViolations;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cherry.bizval.Field;
import cherry.bizval.Severity;
import cherry.bizval.ValidationSpec;
import cherry.bizval.Violation;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

@SuppressWarnings("NonAsciiCharacters") // 試験メソッド名に日本語を使う
class ViolationAssertionsTest {

    record Item(@Nullable String code, @Nullable String name) {}

    static final Field<Item, String> CODE = Field.of("code", "コード", Item::code);
    static final Field<Item, String> NAME = Field.of("name", "名前", Item::name);

    static final ValidationSpec<Item> SPEC = ValidationSpec.<Item>builder()
            .check(CODE, "code.length", "3 文字であること", c -> c.length() == 3)
            .required(NAME, "name.required", "必須")
            .check(CODE, "code.upper", "大文字であること", c -> c.equals(c.toUpperCase(java.util.Locale.ROOT))).warning()
            .build();

    static List<Violation> validate(@Nullable String code, @Nullable String name) {
        return SPEC.newSession().validate(new Item(code, name));
    }

    @Test
    void 成り立つ照合() {
        assertThatViolations(validate("ABC", "N")).hasNoViolations().hasNoErrors();
        assertThatViolations(validate("abc", "N")).hasNoErrors()
                .containsExactlyRuleIds("code.upper")
                .warnings().containsExactlyRuleIds("code.upper");
        List<Violation> violations = validate("ab", null);
        assertThatViolations(violations).hasErrors()
                .containsExactlyRuleIds("code.length", "name.required")
                .containsRuleIds("name.required")
                .doesNotContainRuleIds("code.upper")
                .errors().containsExactlyRuleIds("code.length", "name.required");
        assertThatViolations(violations).warnings().hasNoViolations();
        assertThatViolations(violations).violation("code.length")
                .hasRuleId("code.length").hasFields("code").isError().hasSeverity(Severity.ERROR)
                .hasMessage("コードが条件（3 文字であること）に合いません: ab").hasValue("ab").isError();
        assertThatViolations(violations).violation("name.required").hasValue(null);
        assertThatViolation(new Violation("w", List.of(), Severity.WARNING, "m")).isWarning().hasFields();
    }

    @Test
    void 一覧の照合の失敗() {
        List<Violation> violations = validate("ab", null);
        assertThatThrownBy(() -> assertThatViolations(violations).hasNoViolations())
                .isInstanceOf(AssertionError.class).hasMessageContaining("違反がないことを期待しました")
                .hasMessageContaining("code.length[code](ERROR): コードが条件（3 文字であること）に合いません: ab");
        assertThatThrownBy(() -> assertThatViolations(violations).hasNoErrors())
                .isInstanceOf(AssertionError.class).hasMessageContaining("エラーがないことを期待しました");
        assertThatThrownBy(() -> assertThatViolations(validate("abc", "N")).hasErrors())
                .isInstanceOf(AssertionError.class).hasMessageContaining("エラーがあることを期待しました");
        assertThatThrownBy(() -> assertThatViolations(violations).containsExactlyRuleIds("name.required", "code.length"))
                .isInstanceOf(AssertionError.class)
                .hasMessageContaining("[name.required, code.length] であることを期待しましたが、[code.length, name.required] でした");
        assertThatThrownBy(() -> assertThatViolations(violations).containsRuleIds("code.length", "code.upper"))
                .isInstanceOf(AssertionError.class).hasMessageContaining("[code.upper] が含まれることを期待しました");
        assertThatThrownBy(() -> assertThatViolations(violations).doesNotContainRuleIds("code.upper", "name.required"))
                .isInstanceOf(AssertionError.class).hasMessageContaining("[name.required] が含まれないことを期待しました");
        assertThatThrownBy(() -> assertThatViolations(violations).violation("code.upper"))
                .isInstanceOf(AssertionError.class).hasMessageContaining("ルール code.upper の違反がちょうど 1 件あることを期待しましたが、0 件でした");
    }

    @Test
    void 違反の照合の失敗() {
        Violation v = new Violation("r", List.of("a"), Severity.ERROR, "m", 1);
        assertThatThrownBy(() -> assertThatViolation(v).hasRuleId("x"))
                .isInstanceOf(AssertionError.class).hasMessageContaining("ルールの ID が x であることを期待しましたが、r でした");
        assertThatThrownBy(() -> assertThatViolation(v).hasFields("a", "b"))
                .isInstanceOf(AssertionError.class).hasMessageContaining("ルール r の項目が [a, b] であることを期待しましたが、[a] でした");
        assertThatThrownBy(() -> assertThatViolation(v).isWarning())
                .isInstanceOf(AssertionError.class).hasMessageContaining("ルール r の重さが WARNING であることを期待しましたが、ERROR でした");
        assertThatThrownBy(() -> assertThatViolation(v).hasValue(2))
                .isInstanceOf(AssertionError.class).hasMessageContaining("ルール r の値が 2 であることを期待しましたが、1 でした");
        assertThatThrownBy(() -> assertThatViolation(v).hasMessage("x"))
                .isInstanceOf(AssertionError.class).hasMessageContaining("ルール r のメッセージが「x」であることを期待しましたが、「m」でした");
    }
}
