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
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ValidationSpecTest {

    record Item(@Nullable String code, @Nullable LocalDate from, @Nullable LocalDate to, @Nullable String kind,
            @Nullable String note) {}

    static final Field<Item, String> CODE = Field.of("code", "コード", Item::code);
    static final Field<Item, LocalDate> FROM = Field.of("from", "開始日", Item::from);
    static final Field<Item, LocalDate> TO = Field.of("to", "終了日", Item::to);
    static final Field<Item, String> NOTE = Field.of("note", "備考", Item::note);

    static final LocalDate D1 = LocalDate.of(2026, 12, 1);
    static final LocalDate D2 = LocalDate.of(2026, 12, 2);

    static Item item(@Nullable String code) {
        return new Item(code, D1, D2, "A", null);
    }

    static List<String> ids(List<Violation> violations) {
        return violations.stream().map(Violation::ruleId).toList();
    }

    @Nested
    class Check {

        final ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                .check(CODE, "code.length", "3 文字であること", c -> c.length() == 3)
                .build();

        @Test
        void passes() {
            assertThat(spec.newSession().validate(item("ABC"))).isEmpty();
        }

        @Test
        void failsWithDefaultMessage() {
            List<Violation> violations = spec.newSession().validate(item("AB"));
            assertThat(violations).containsExactly(
                    new Violation("code.length", List.of("code"), Severity.ERROR, "コードが条件（3 文字であること）に合いません: AB", "AB"));
        }

        @Test
        void skipsNull() {
            assertThat(spec.newSession().validate(item(null))).isEmpty();
        }
    }

    @Nested
    class ErrorStopsLaterRulesOfSameField {

        final ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                .check(CODE, "code.length", "3 文字であること", c -> c.length() == 3)
                .check(CODE, "code.upper", "大文字であること", c -> c.equals(c.toUpperCase(Locale.ROOT)))
                .rule("code.vs.note", "コードと備考の関係", _ -> false).on(CODE)
                .check(FROM, "from.month", "12 月であること", d -> d.getMonthValue() == 12)
                .build();

        @Test
        void laterRulesOfFailedFieldAreSkipped() {
            assertThat(ids(spec.newSession().validate(item("ab")))).containsExactly("code.length");
        }

        @Test
        void otherFieldsAreStillEvaluated() {
            Item item = new Item("ab", LocalDate.of(2026, 11, 1), D2, "A", null);
            assertThat(ids(spec.newSession().validate(item))).containsExactly("code.length", "from.month");
        }

        @Test
        void warningDoesNotStopLaterRules() {
            ValidationSpec<Item> withWarning = ValidationSpec.<Item>builder()
                    .check(CODE, "code.length", "3 文字であること", c -> c.length() == 3).warning()
                    .check(CODE, "code.upper", "大文字であること", c -> c.equals(c.toUpperCase(Locale.ROOT)))
                    .build();
            List<Violation> violations = withWarning.newSession().validate(item("ab"));
            assertThat(violations).extracting(Violation::ruleId, Violation::severity)
                    .containsExactly(
                            org.assertj.core.groups.Tuple.tuple("code.length", Severity.WARNING),
                            org.assertj.core.groups.Tuple.tuple("code.upper", Severity.ERROR));
        }
    }

    @Nested
    @SuppressWarnings({"NullAway", "DataFlowIssue"}) // from・to は on(FROM, TO) で null でないときだけ評価される
    class CrossFieldRule {

        final ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                .rule("period.order", "開始日が終了日以前であること", i -> !i.from().isAfter(i.to())).on(FROM, TO)
                .build();

        @Test
        void fails() {
            List<Violation> violations = spec.newSession().validate(new Item("A", D2, D1, "A", null));
            assertThat(violations).containsExactly(new Violation(
                    "period.order", List.of("from", "to"), Severity.ERROR, "開始日・終了日が条件（開始日が終了日以前であること）に合いません"));
        }

        @Test
        void skipsWhenAnyFieldIsNull() {
            assertThat(spec.newSession().validate(new Item("A", D2, null, "A", null))).isEmpty();
        }

        @Test
        void ruleWithoutFieldsHasNoLabel() {
            ValidationSpec<Item> noFields = ValidationSpec.<Item>builder()
                    .rule("always", "いつも NG", _ -> false)
                    .build();
            assertThat(noFields.newSession().validate(item("A")))
                    .extracting(Violation::message).containsExactly("条件（いつも NG）に合いません");
        }
    }

    @Nested
    class WhenAndRequired {

        final ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                .when("区分が B", i -> "B".equals(i.kind()), b -> b
                        .required(NOTE, "note.required", "区分が B なら備考が必須")
                        .check(NOTE, "note.length", "10 文字以内であること", n -> n.length() <= 10))
                .build();

        @Test
        void conditionNotMet() {
            assertThat(spec.newSession().validate(item("A"))).isEmpty();
        }

        @Test
        void requiredFails() {
            List<Violation> violations = spec.newSession().validate(new Item("A", D1, D2, "B", null));
            assertThat(violations).containsExactly(new Violation(
                    "note.required", List.of("note"), Severity.ERROR, "備考がありません（区分が B なら備考が必須）"));
        }

        @Test
        void nestedRuleEvaluatedWhenConditionMet() {
            List<Violation> violations = spec.newSession().validate(new Item("A", D1, D2, "B", "12345678901"));
            assertThat(ids(violations)).containsExactly("note.length");
        }
    }

    @Nested
    class Unique {

        final ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                .unique(CODE, "code.unique", "重複しないこと")
                .check(FROM, "from.month", "12 月であること", d -> d.getMonthValue() == 12)
                .build();

        @Test
        void laterOneIsViolation() {
            ValidationSession<Item> session = spec.newSession();
            assertThat(session.validate(item("A"))).isEmpty();
            assertThat(session.validate(item("A"))).containsExactly(
                    new Violation("code.unique", List.of("code"), Severity.ERROR, "コードが条件（重複しないこと）に合いません: A", "A"));
            assertThat(session.validate(item("B"))).isEmpty();
        }

        @Test
        void keyOfTargetWithErrorsIsNotRemembered() {
            ValidationSession<Item> session = spec.newSession();
            // 先の対象は別の理由でエラー → キーを覚えない → 後の対象は重なりにしない
            assertThat(ids(session.validate(new Item("A", LocalDate.of(2026, 11, 1), D2, "A", null))))
                    .containsExactly("from.month");
            assertThat(session.validate(item("A"))).isEmpty();
            assertThat(ids(session.validate(item("A")))).containsExactly("code.unique");
        }

        @Test
        void keyOfTargetWithWarningsOnlyIsRemembered() {
            ValidationSpec<Item> withWarning = ValidationSpec.<Item>builder()
                    .unique(CODE, "code.unique", "重複しないこと")
                    .check(FROM, "from.month", "12 月であること", d -> d.getMonthValue() == 12).warning()
                    .build();
            ValidationSession<Item> session = withWarning.newSession();
            assertThat(ids(session.validate(new Item("A", LocalDate.of(2026, 11, 1), D2, "A", null))))
                    .containsExactly("from.month");
            assertThat(ids(session.validate(item("A")))).containsExactly("code.unique");
        }

        @Test
        void evaluatedAfterOtherRulesAndSkippedWhenFieldFailed() {
            ValidationSpec<Item> spec2 = ValidationSpec.<Item>builder()
                    .unique(CODE, "code.unique", "重複しないこと")
                    .check(CODE, "code.length", "1 文字であること", c -> c.length() == 1)
                    .build();
            ValidationSession<Item> session = spec2.newSession();
            assertThat(session.validate(item("A"))).isEmpty();
            assertThat(ids(session.validate(item("AA")))).containsExactly("code.length");
        }

        @Test
        void sessionsAreIndependent() {
            spec.newSession().validate(item("A"));
            assertThat(spec.newSession().validate(item("A"))).isEmpty();
        }

        @Test
        @SuppressWarnings("DataFlowIssue") // code・from は null でない対象だけを検査する
        void compositeKey() {
            ValidationSpec<Item> composite = ValidationSpec.<Item>builder()
                    .unique("code-from.unique", "コードと開始日の組が重複しないこと", i -> List.of(i.code(), i.from()))
                    .on(CODE, FROM)
                    .build();
            ValidationSession<Item> session = composite.newSession();
            assertThat(session.validate(item("A"))).isEmpty();
            assertThat(session.validate(new Item("A", D2, D2, "A", null))).isEmpty();
            assertThat(ids(session.validate(item("A")))).containsExactly("code-from.unique");
        }
    }

    @Nested
    class Modifiers {

        @Test
        void customMessage() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .check(CODE, "code.length", "3 文字であること", c -> c.length() == 3).message("コードは 3 文字です")
                    .build();
            assertThat(spec.newSession().validate(item("A"))).extracting(Violation::message)
                    .containsExactly("コードは 3 文字です");
        }

        @Test
        void onIsRejectedForCheck() {
            ValidationSpecBuilder<Item> builder = ValidationSpec.<Item>builder()
                    .check(CODE, "code.length", "3 文字であること", c -> c.length() == 3);
            assertThatThrownBy(() -> builder.on(FROM)).isInstanceOf(IllegalStateException.class);
        }

        @Test
        void modifierAfterWhenIsRejected() {
            ValidationSpecBuilder<Item> builder = ValidationSpec.<Item>builder()
                    .when("常に", _ -> true, b -> b.required(NOTE, "note.required", "必須"));
            assertThatThrownBy(builder::warning).isInstanceOf(IllegalStateException.class);
        }

        @Test
        void duplicateIdIsRejectedAcrossWhen() {
            ValidationSpecBuilder<Item> builder = ValidationSpec.<Item>builder()
                    .required(NOTE, "dup", "必須");
            assertThatThrownBy(() -> builder.when("常に", _ -> true, b -> b.required(CODE, "dup", "必須")))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("dup");
        }
    }

    @Nested
    class Errors {

        @Test
        void exceptionInRuleIsProgrammingError() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .check(CODE, "code.boom", "例外", _ -> {
                        throw new IllegalStateException("boom");
                    })
                    .build();
            assertThatThrownBy(() -> spec.newSession().validate(item("A")))
                    .isInstanceOf(ValidationRuleException.class).hasMessageContaining("code.boom")
                    .hasCauseInstanceOf(IllegalStateException.class);
        }

        @Test
        void exceptionInConditionIsProgrammingError() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .when("例外の条件", _ -> {
                        throw new IllegalStateException("boom");
                    }, b -> b.required(NOTE, "note.required", "必須"))
                    .build();
            assertThatThrownBy(() -> spec.newSession().validate(item("A")))
                    .isInstanceOf(ValidationRuleException.class).hasMessageContaining("例外の条件");
        }
    }

    @Test
    void describesRules() {
        ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                .check(CODE, "code.length", "3 文字であること", c -> c.length() == 3)
                .when("区分が B", i -> "B".equals(i.kind()), b -> b
                        .required(NOTE, "note.required", "備考が必須").warning())
                .rule("period.order", "開始日が終了日以前であること", _ -> true).on(FROM, TO)
                .build();
        assertThat(spec.rules()).containsExactly(
                new RuleDescriptor("code.length", RuleKind.CHECK, List.of("コード"), List.of(), "3 文字であること", Severity.ERROR),
                new RuleDescriptor("note.required", RuleKind.REQUIRED, List.of("備考"), List.of("区分が B"), "備考が必須", Severity.WARNING),
                new RuleDescriptor("period.order", RuleKind.RULE, List.of("開始日", "終了日"), List.of(), "開始日が終了日以前であること",
                        Severity.ERROR));
    }
}
