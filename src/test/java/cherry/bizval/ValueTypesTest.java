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

package cherry.bizval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 値の型（{@link Field}・{@link Violation}・{@link RuleDescriptor}）。 */
@SuppressWarnings({"NullAway", "DataFlowIssue", "NullableProblems", "NonAsciiCharacters"}) // null を渡したときの例外を確かめるため。試験メソッド名に日本語を使う
class ValueTypesTest {

    @Nested
    class FieldTest {

        @Test
        void 値を取り出す() {
            Field<String, Integer> length = Field.of("length", "長さ", String::length);
            assertThat(length.get("abc")).isEqualTo(3);
            assertThat(length).isEqualTo(new Field<>("length", "長さ", length.getter()));
        }

        @Test
        void nullの引数は名前付きのNullPointerException() {
            Function<String, @Nullable Object> getter = s -> s;
            assertThatThrownBy(() -> Field.of(null, "表示名", getter))
                    .isInstanceOf(NullPointerException.class).hasMessage("name");
            assertThatThrownBy(() -> Field.of("name", null, getter))
                    .isInstanceOf(NullPointerException.class).hasMessage("label");
            assertThatThrownBy(() -> Field.of("name", "表示名", null))
                    .isInstanceOf(NullPointerException.class).hasMessage("getter");
            // null の検査は空白の検査より先
            assertThatThrownBy(() -> Field.of(" ", "表示名", null))
                    .isInstanceOf(NullPointerException.class).hasMessage("getter");
        }

        @Test
        void 空白だけの名前と表示名は拒む() {
            Function<String, @Nullable Object> getter = s -> s;
            assertThatThrownBy(() -> Field.of(" ", "表示名", getter))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("項目名が空です");
            assertThatThrownBy(() -> Field.of("code", "\t", getter))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("表示名が空です: code");
        }
    }

    @Nested
    class ViolationTest {

        @Test
        void エラーかどうか() {
            Violation error = new Violation("e", List.of(), Severity.ERROR, "m");
            Violation warning = new Violation("w", List.of("a"), Severity.WARNING, "m");
            assertThat(error.isError()).isTrue();
            assertThat(warning.isError()).isFalse();
            assertThat(Violation.hasErrors(List.of())).isFalse();
            assertThat(Violation.hasErrors(List.of(warning))).isFalse();
            assertThat(Violation.hasErrors(List.of(warning, error))).isTrue();
        }

        @Test
        void 値を持つ違反と持たない違反() {
            Violation withValue = new Violation("r", List.of("a"), Severity.ERROR, "m", 42);
            assertThat(withValue.value()).isEqualTo(42);
            assertThat(new Violation("r", List.of("a"), Severity.ERROR, "m"))
                    .isEqualTo(new Violation("r", List.of("a"), Severity.ERROR, "m", null))
                    .isNotEqualTo(withValue);
        }

        @Test
        void 項目名は写す() {
            List<String> fields = new ArrayList<>(List.of("a"));
            Violation violation = new Violation("r", fields, Severity.ERROR, "m");
            fields.add("b");
            assertThat(violation.fields()).containsExactly("a");
            assertThatThrownBy(() -> violation.fields().add("c")).isInstanceOf(UnsupportedOperationException.class);
        }

        @Test
        void nullの引数を拒む() {
            assertThatThrownBy(() -> new Violation(null, List.of(), Severity.ERROR, "m"))
                    .isInstanceOf(NullPointerException.class).hasMessage("ruleId");
            assertThatThrownBy(() -> new Violation("r", List.of(), null, "m"))
                    .isInstanceOf(NullPointerException.class).hasMessage("severity");
            assertThatThrownBy(() -> new Violation("r", List.of(), Severity.ERROR, null))
                    .isInstanceOf(NullPointerException.class).hasMessage("message");
            assertThatThrownBy(() -> new Violation("r", null, Severity.ERROR, "m"))
                    .isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> new Violation("r", Arrays.asList("a", null), Severity.ERROR, "m"))
                    .isInstanceOf(NullPointerException.class);
        }
    }

    @Nested
    class RuleDescriptorTest {

        @Test
        void 一覧は写す() {
            List<String> fields = new ArrayList<>(List.of("コード"));
            List<String> conditions = new ArrayList<>(List.of("条件"));
            RuleDescriptor descriptor = new RuleDescriptor("r", RuleKind.RULE, fields, conditions, "説明", Severity.ERROR);
            fields.clear();
            conditions.clear();
            assertThat(descriptor.fields()).containsExactly("コード");
            assertThat(descriptor.conditions()).containsExactly("条件");
        }
    }
}
