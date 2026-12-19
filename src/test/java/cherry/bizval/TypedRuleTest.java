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

import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** 型付きの値で書く項目間のルール（{@code rule(first, second, ...)}）。 */
@SuppressWarnings("NonAsciiCharacters") // 試験メソッド名に日本語を使う
class TypedRuleTest {

    record Period(@Nullable LocalDate from, @Nullable LocalDate to) {}

    static final Field<Period, LocalDate> FROM = Field.of("from", "開始日", Period::from);
    static final Field<Period, LocalDate> TO = Field.of("to", "終了日", Period::to);

    static final LocalDate D1 = LocalDate.of(2026, 12, 1);
    static final LocalDate D2 = LocalDate.of(2026, 12, 2);

    final ValidationSpec<Period> spec = ValidationSpec.<Period>builder()
            .rule(FROM, TO, "period.order", "開始日が終了日以前であること", (from, to) -> !from.isAfter(to))
            .check(TO, "to.month", "12 月であること", d -> d.getMonthValue() == 12)
            .build();

    @Test
    void 合わなければ違反() {
        assertThat(spec.newSession().validate(new Period(D2, D1))).containsExactly(new Violation("period.order",
                List.of("from", "to"), Severity.ERROR, "開始日・終了日が条件（開始日が終了日以前であること）に合いません"));
        assertThat(spec.newSession().validate(new Period(D1, D2))).isEmpty();
    }

    @Test
    void どちらかがnullなら評価しない() {
        assertThat(spec.newSession().validate(new Period(null, D1))).isEmpty();
        assertThat(spec.newSession().validate(new Period(D1, null))).isEmpty();
    }

    @Test
    void エラーで両方の項目が失敗する() {
        assertThat(spec.newSession().validate(new Period(D2, LocalDate.of(2026, 11, 1))))
                .extracting(Violation::ruleId).containsExactly("period.order");
    }

    @Test
    void 失敗した項目があれば評価しない() {
        ValidationSpec<Period> s = ValidationSpec.<Period>builder()
                .check(FROM, "from.month", "11 月であること", d -> d.getMonthValue() == 11)
                .rule(FROM, TO, "period.order", "開始日が終了日以前であること", (from, to) -> !from.isAfter(to))
                .build();
        assertThat(s.newSession().validate(new Period(D2, D1)))
                .extracting(Violation::ruleId).containsExactly("from.month");
    }

    @Test
    void 修飾と説明() {
        ValidationSpec<Period> s = ValidationSpec.<Period>builder()
                .rule(FROM, TO, "period.order", "開始日が終了日以前であること", (from, to) -> !from.isAfter(to))
                .warning().message("期間が逆です")
                .build();
        assertThat(s.newSession().validate(new Period(D2, D1))).containsExactly(
                new Violation("period.order", List.of("from", "to"), Severity.WARNING, "期間が逆です"));
        assertThat(s.rules()).containsExactly(new RuleDescriptor("period.order", RuleKind.RULE, List.of("開始日", "終了日"),
                List.of(), "開始日が終了日以前であること", Severity.WARNING));
        assertThatThrownBy(() -> ValidationSpec.<Period>builder()
                .rule(FROM, TO, "period.order", "説明", (_, _) -> true).on(FROM))
                .isInstanceOf(IllegalStateException.class).hasMessage("ルール period.order には on(...) で項目を示せません");
    }

    @Test
    @SuppressWarnings({"NullAway", "DataFlowIssue"}) // null を渡したときの例外を確かめるため
    void 引数と例外() {
        ValidationSpecBuilder<Period> b = ValidationSpec.builder();
        assertThatThrownBy(() -> b.rule(FROM, TO, null, null, null))
                .isInstanceOf(NullPointerException.class).hasMessage("test");
        assertThatThrownBy(() -> b.rule(FROM, TO, " ", "説明", (_, _) -> true))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("ルールの ID が空です");
        assertThatThrownBy(() -> b.rule(null, TO, "r", "説明", (_, _) -> true))
                .isInstanceOf(NullPointerException.class);
        ValidationSpec<Period> failing = ValidationSpec.<Period>builder()
                .rule(FROM, TO, "r", "説明", (_, _) -> {
                    throw new IllegalStateException("boom");
                })
                .build();
        assertThatThrownBy(() -> failing.newSession().validate(new Period(D1, D2)))
                .isInstanceOf(ValidationRuleException.class).hasMessage("ルール r の判定が例外を投げました")
                .hasCauseInstanceOf(IllegalStateException.class);
    }
}
