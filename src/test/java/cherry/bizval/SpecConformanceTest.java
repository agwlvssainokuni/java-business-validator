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
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** 仕様書の振る舞い（組み立ての検査・評価の手順・例外・メッセージ）。{@link ValidationSpecTest} を補う。 */
@SuppressWarnings({"NullAway", "DataFlowIssue", "NonAsciiCharacters"}) // null を渡したときの例外を確かめるため。試験メソッド名に日本語を使う
class SpecConformanceTest {

    record Item(@Nullable String code, @Nullable String name, @Nullable String kind) {}

    static final Field<Item, String> CODE = Field.of("code", "コード", Item::code);
    static final Field<Item, String> NAME = Field.of("name", "名前", Item::name);

    static List<String> ids(List<Violation> violations) {
        return violations.stream().map(Violation::ruleId).toList();
    }

    @Nested
    class 組み立ての引数 {

        final ValidationSpecBuilder<Item> b = ValidationSpec.builder();

        @Test
        void IDと説明の検査() {
            assertThatThrownBy(() -> b.required(CODE, null, "説明"))
                    .isInstanceOf(NullPointerException.class).hasMessage("ルールの ID");
            assertThatThrownBy(() -> b.required(CODE, " ", "説明"))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("ルールの ID が空です");
            assertThatThrownBy(() -> b.required(CODE, "id", null))
                    .isInstanceOf(NullPointerException.class).hasMessage("ルールの説明");
            assertThatThrownBy(() -> b.required(CODE, "id", ""))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("ルールの説明が空です");
        }

        @Test
        void 種類ごとの検査はIDの検査より先() {
            assertThatThrownBy(() -> b.check(CODE, null, null, null))
                    .isInstanceOf(NullPointerException.class).hasMessage("test");
            assertThatThrownBy(() -> b.rule(null, null, null))
                    .isInstanceOf(NullPointerException.class).hasMessage("test");
            assertThatThrownBy(() -> b.unique((String) null, null, null))
                    .isInstanceOf(NullPointerException.class).hasMessage("key");
        }

        @Test
        void 項目がnull() {
            assertThatThrownBy(() -> b.check(null, "a", "説明", _ -> true)).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> b.required(null, "b", "説明")).isInstanceOf(NullPointerException.class);
            assertThatThrownBy(() -> b.unique(null, "c", "説明"))
                    .isInstanceOf(NullPointerException.class);
        }

        @Test
        void whenの引数() {
            assertThatThrownBy(() -> b.when(null, _ -> true, _ -> {}))
                    .isInstanceOf(NullPointerException.class).hasMessage("description");
            assertThatThrownBy(() -> b.when("条件", null, _ -> {}))
                    .isInstanceOf(NullPointerException.class).hasMessage("condition");
        }

        @Test
        void IDの重なり() {
            b.required(CODE, "dup", "説明");
            assertThatThrownBy(() -> b.check(CODE, "dup", "説明", _ -> true))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("ルールの ID が重なっています: dup");
            // when の中どうしでも検出する
            ValidationSpecBuilder<Item> b2 = ValidationSpec.<Item>builder()
                    .when("条件1", _ -> true, c -> c.required(CODE, "inner", "説明"));
            assertThatThrownBy(() -> b2.when("条件2", _ -> true, c -> c.required(NAME, "inner", "説明")))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("ルールの ID が重なっています: inner");
        }
    }

    @Nested
    class 修飾 {

        @Test
        void ルールがないときの修飾() {
            ValidationSpecBuilder<Item> b = ValidationSpec.builder();
            assertThatThrownBy(b::warning)
                    .isInstanceOf(IllegalStateException.class).hasMessage("直前がルールではありません");
            assertThatThrownBy(() -> b.message("m"))
                    .isInstanceOf(IllegalStateException.class).hasMessage("直前がルールではありません");
            assertThatThrownBy(() -> b.on(CODE))
                    .isInstanceOf(IllegalStateException.class).hasMessage("直前がルールではありません");
        }

        @Test
        void whenの後の修飾() {
            ValidationSpecBuilder<Item> b = ValidationSpec.<Item>builder()
                    .when("常に", _ -> true, c -> c.required(CODE, "r", "説明"));
            assertThatThrownBy(b::warning)
                    .isInstanceOf(IllegalStateException.class).hasMessage("直前がルールではありません");
        }

        @Test
        void onを使えないルール() {
            assertThatThrownBy(() -> ValidationSpec.<Item>builder().check(CODE, "c", "説明", _ -> true).on(NAME))
                    .isInstanceOf(IllegalStateException.class).hasMessage("ルール c には on(...) で項目を示せません");
            assertThatThrownBy(() -> ValidationSpec.<Item>builder().required(CODE, "r", "説明").on(NAME))
                    .isInstanceOf(IllegalStateException.class).hasMessage("ルール r には on(...) で項目を示せません");
            assertThatThrownBy(() -> ValidationSpec.<Item>builder().unique(CODE, "u", "説明").on(NAME))
                    .isInstanceOf(IllegalStateException.class).hasMessage("ルール u には on(...) で項目を示せません");
        }

        @Test
        void メッセージの検査() {
            ValidationSpecBuilder<Item> b = ValidationSpec.<Item>builder().required(CODE, "r", "説明");
            assertThatThrownBy(() -> b.message(null))
                    .isInstanceOf(NullPointerException.class).hasMessage("メッセージ");
            assertThatThrownBy(() -> b.message(" "))
                    .isInstanceOf(IllegalArgumentException.class).hasMessage("メッセージが空です");
        }

        @Test
        void 修飾は重ねられる() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .rule("r", "説明", _ -> false).on(CODE).on(NAME, CODE).on().on(CODE, NAME)
                    .warning().warning()
                    .message("1 つ目").message("2 つ目")
                    .build();
            assertThat(spec.newSession().validate(new Item("A", "B", null)))
                    .containsExactly(new Violation("r", List.of("code", "name"), Severity.WARNING, "2 つ目"));
        }

        @Test
        void onは0個でもよい() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .rule("r", "説明", _ -> false).on(CODE).on()
                    .build();
            assertThat(spec.newSession().validate(new Item(null, null, null)))
                    .containsExactly(new Violation("r", List.of(), Severity.ERROR, "条件（説明）に合いません"));
        }
    }

    @Nested
    class 定義 {

        @Test
        void ルールが0件() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder().build();
            assertThat(spec.newSession().validate(new Item(null, null, null))).isEmpty();
            assertThat(spec.rules()).isEmpty();
        }

        @Test
        void buildの後にBuilderを変えても定義は変わらない() {
            ValidationSpecBuilder<Item> b = ValidationSpec.<Item>builder().check(CODE, "c", "説明", _ -> false);
            ValidationSpec<Item> spec = b.build();
            b.warning().message("変えた").required(NAME, "n", "必須");
            assertThat(spec.newSession().validate(new Item("A", null, null)))
                    .containsExactly(new Violation("c", List.of("code"), Severity.ERROR, "コードが条件（説明）に合いません: A", "A"));
            assertThat(spec.rules()).extracting(RuleDescriptor::id).containsExactly("c");
        }

        @Test
        void 返す一覧は変更できない() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder().required(CODE, "r", "説明").build();
            List<Violation> violations = spec.newSession().validate(new Item(null, null, null));
            assertThatThrownBy(violations::clear).isInstanceOf(UnsupportedOperationException.class);
            assertThatThrownBy(() -> spec.rules().clear()).isInstanceOf(UnsupportedOperationException.class);
        }

        @Test
        void 重複のルールは宣言した位置に並ぶ() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .unique(CODE, "u", "重複しないこと")
                    .when("外", _ -> true, o -> o
                            .when("内", _ -> true, i -> i
                                    .unique("k", "組が重複しないこと", it -> List.of(it.code(), it.name())).on(CODE, NAME)))
                    .required(NAME, "n", "必須")
                    .build();
            assertThat(spec.rules()).containsExactly(
                    new RuleDescriptor("u", RuleKind.UNIQUE, List.of("コード"), List.of(), "重複しないこと", Severity.ERROR),
                    new RuleDescriptor("k", RuleKind.UNIQUE, List.of("コード", "名前"), List.of("外", "内"), "組が重複しないこと", Severity.ERROR),
                    new RuleDescriptor("n", RuleKind.REQUIRED, List.of("名前"), List.of(), "必須", Severity.ERROR));
        }
    }

    @Nested
    class 評価 {

        @Test
        void 対象がnull() {
            ValidationSession<Item> session = ValidationSpec.<Item>builder().build().newSession();
            assertThatThrownBy(() -> session.validate(null))
                    .isInstanceOf(NullPointerException.class).hasMessage("target");
        }

        @Test
        void 入れ子のwhenは外側から順に評価する() {
            List<String> log = new ArrayList<>();
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .when("外", _ -> log.add("外"), o -> o
                            .required(CODE, "outer", "必須")
                            .when("内", _ -> log.add("内"), i -> i
                                    .required(NAME, "inner", "必須")))
                    .build();
            assertThat(ids(spec.newSession().validate(new Item(null, null, null)))).containsExactly("outer", "inner");
            assertThat(log).containsExactly("外", "内");
        }

        @Test
        void 外側の条件が成り立たなければ内側の条件も評価しない() {
            List<String> log = new ArrayList<>();
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .when("外", _ -> false, o -> o
                            .when("内", _ -> log.add("内"), i -> i.required(NAME, "inner", "必須")))
                    .build();
            assertThat(spec.newSession().validate(new Item(null, null, null))).isEmpty();
            assertThat(log).isEmpty();
        }

        @Test
        void whenの条件は失敗した項目に関わらず評価する() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .required(CODE, "code.required", "必須")
                    .when("コードがない", i -> i.code() == null, b -> b
                            .required(NAME, "name.required", "コードがなければ名前が必須"))
                    .build();
            assertThat(ids(spec.newSession().validate(new Item(null, null, null))))
                    .containsExactly("code.required", "name.required");
        }

        @Test
        void requiredのエラーで項目が失敗する() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .required(CODE, "code.required", "必須")
                    .rule("r", "説明", _ -> false).on(NAME, CODE)
                    .build();
            assertThat(ids(spec.newSession().validate(new Item(null, "N", null)))).containsExactly("code.required");
        }

        @Test
        void ruleのエラーで関わる項目すべてが失敗する() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .rule("r", "説明", _ -> false).on(CODE, NAME)
                    .check(CODE, "code", "説明", _ -> false)
                    .check(NAME, "name", "説明", _ -> false)
                    .build();
            assertThat(ids(spec.newSession().validate(new Item("C", "N", null)))).containsExactly("r");
        }

        @Test
        void 関わる項目のないruleは失敗した項目があっても評価する() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .check(CODE, "code", "説明", _ -> false)
                    .rule("r", "説明", _ -> false)
                    .build();
            assertThat(ids(spec.newSession().validate(new Item("C", null, null)))).containsExactly("code", "r");
        }
    }

    @Nested
    class whenに関わる項目 {

        final List<String> log = new ArrayList<>();

        final ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                .check(CODE, "code", "3 文字であること", c -> c.length() == 3)
                .when("コードが A で始まる", i -> {
                    log.add("条件");
                    return i.code().startsWith("A");
                }, b -> b
                        .required(NAME, "name", "必須")
                        .unique(CODE, "u", "重複しないこと"))
                .on(CODE)
                .build();

        @Test
        void 項目が失敗していれば条件を評価せず中も評価しない() {
            ValidationSession<Item> session = spec.newSession();
            assertThat(ids(session.validate(new Item("AB", null, null)))).containsExactly("code");
            assertThat(log).isEmpty();
        }

        @Test
        void 項目の値がnullなら条件を評価せず中も評価しない() {
            assertThat(spec.newSession().validate(new Item(null, null, null))).isEmpty();
            assertThat(log).isEmpty();
        }

        @Test
        void 項目に問題がなければ条件を評価する() {
            ValidationSession<Item> session = spec.newSession();
            assertThat(ids(session.validate(new Item("ABC", null, null)))).containsExactly("name");
            assertThat(session.validate(new Item("ABC", "N", null))).isEmpty();
            assertThat(ids(session.validate(new Item("ABC", "N", null)))).containsExactly("u");
            assertThat(session.validate(new Item("XYZ", null, null))).isEmpty();
            assertThat(log).hasSize(4);
        }

        @Test
        void 警告では条件を評価する() {
            ValidationSpec<Item> withWarning = ValidationSpec.<Item>builder()
                    .check(CODE, "code", "3 文字であること", c -> c.length() == 3).warning()
                    .when("常に", _ -> true, b -> b.required(NAME, "name", "必須")).on(CODE)
                    .build();
            assertThat(ids(withWarning.newSession().validate(new Item("AB", null, null))))
                    .containsExactly("code", "name");
        }

        @Test
        void onは置き換え() {
            ValidationSpec<Item> replaced = ValidationSpec.<Item>builder()
                    .check(CODE, "code", "3 文字であること", c -> c.length() == 3)
                    .when("常に", _ -> true, b -> b.required(NAME, "name", "必須")).on(CODE).on()
                    .build();
            assertThat(ids(replaced.newSession().validate(new Item("AB", null, null))))
                    .containsExactly("code", "name");
        }

        @Test
        void whenの後の修飾はonだけ() {
            ValidationSpecBuilder<Item> b = ValidationSpec.<Item>builder()
                    .when("常に", _ -> true, c -> c.required(NAME, "name", "必須")).on(CODE);
            assertThatThrownBy(b::warning)
                    .isInstanceOf(IllegalStateException.class).hasMessage("直前がルールではありません");
            assertThatThrownBy(() -> b.message("m"))
                    .isInstanceOf(IllegalStateException.class).hasMessage("直前がルールではありません");
        }

        @Test
        void 項目の取り出しの例外() {
            Field<Item, String> boom = Field.of("boom", "爆発", _ -> {
                throw new IllegalStateException("boom");
            });
            ValidationSpec<Item> failing = ValidationSpec.<Item>builder()
                    .when("区分が A", _ -> true, b -> b.required(NAME, "name", "必須")).on(boom)
                    .build();
            assertThatThrownBy(() -> failing.newSession().validate(new Item(null, null, null)))
                    .isInstanceOf(ValidationRuleException.class)
                    .hasMessage("条件「区分が A」の項目の取り出しが例外を投げました")
                    .hasCauseInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    class 重複 {

        @Test
        void キーがnullなら評価せず覚えない() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .unique(CODE, "u", "重複しないこと")
                    .build();
            ValidationSession<Item> session = spec.newSession();
            assertThat(session.validate(new Item(null, null, null))).isEmpty();
            assertThat(session.validate(new Item(null, null, null))).isEmpty();
        }

        @Test
        void キーの関数がnullを返せば評価しない() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .unique("u", "重複しないこと", Item::name)
                    .build();
            ValidationSession<Item> session = spec.newSession();
            assertThat(session.validate(new Item("A", null, null))).isEmpty();
            assertThat(session.validate(new Item("A", null, null))).isEmpty();
        }

        @Test
        void 関わる項目のない重複のメッセージ() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .unique("u", "名前が重複しないこと", Item::name)
                    .build();
            ValidationSession<Item> session = spec.newSession();
            session.validate(new Item("A", "N", null));
            assertThat(session.validate(new Item("B", "N", null)))
                    .containsExactly(new Violation("u", List.of(), Severity.ERROR, "条件（名前が重複しないこと）に合いません: N", "N"));
        }

        @Test
        void 条件が成り立たなければ重複のルールを評価せず覚えない() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .when("区分が A", i -> "A".equals(i.kind()), b -> b
                            .unique(CODE, "u", "重複しないこと"))
                    .build();
            ValidationSession<Item> session = spec.newSession();
            assertThat(session.validate(new Item("X", null, "B"))).isEmpty();
            assertThat(session.validate(new Item("X", null, "A"))).isEmpty();
            assertThat(ids(session.validate(new Item("X", null, "A")))).containsExactly("u");
        }

        @Test
        void 警告の重複() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .unique(CODE, "u", "重複しないこと").warning()
                    .check(CODE, "c", "説明", _ -> true)
                    .build();
            ValidationSession<Item> session = spec.newSession();
            assertThat(session.validate(new Item("X", null, null))).isEmpty();
            List<Violation> second = session.validate(new Item("X", null, null));
            assertThat(second).extracting(Violation::severity).containsExactly(Severity.WARNING);
            assertThat(ids(session.validate(new Item("X", null, null)))).containsExactly("u");
        }

        @Test
        void ルールごとにキーを覚える() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .unique(CODE, "code.u", "重複しないこと")
                    .unique(NAME, "name.u", "重複しないこと")
                    .build();
            ValidationSession<Item> session = spec.newSession();
            assertThat(session.validate(new Item("X", "Y", null))).isEmpty();
            // 値が同じでもルールが違えば重複にしない
            assertThat(session.validate(new Item("Y", "X", null))).isEmpty();
            assertThat(ids(session.validate(new Item("X", "X", null)))).containsExactly("code.u", "name.u");
        }

        @Test
        void 重複のエラーの後の重複のルールは評価しない() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .unique(CODE, "u1", "重複しないこと")
                    .unique("u2", "組が重複しないこと", i -> List.of(i.code(), i.kind())).on(CODE)
                    .build();
            ValidationSession<Item> session = spec.newSession();
            session.validate(new Item("X", null, "A"));
            assertThat(ids(session.validate(new Item("X", null, "A")))).containsExactly("u1");
        }
    }

    @Nested
    class 違反の値 {

        @Test
        void checkは項目の値で固定のメッセージでも持つ() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .check(CODE, "c", "説明", _ -> false).message("固定")
                    .build();
            assertThat(spec.newSession().validate(new Item("AB", null, null)))
                    .extracting(Violation::value).containsExactly("AB");
        }

        @Test
        void 重複はキー() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .unique("k", "組が重複しないこと", i -> List.of(i.code(), i.name())).on(CODE, NAME)
                    .build();
            ValidationSession<Item> session = spec.newSession();
            session.validate(new Item("A", "B", null));
            assertThat(session.validate(new Item("A", "B", null)))
                    .extracting(Violation::value).containsExactly(List.of("A", "B"));
        }

        @Test
        void ruleとrequiredはnull() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .required(CODE, "req", "必須")
                    .rule("r", "説明", _ -> false)
                    .build();
            assertThat(spec.newSession().validate(new Item(null, null, null)))
                    .extracting(Violation::value).containsExactly(null, null);
        }
    }

    @Nested
    class 例外 {

        @Test
        void checkの値の取り出しの例外() {
            Field<Item, String> boom = Field.of("boom", "爆発", _ -> {
                throw new IllegalStateException("boom");
            });
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder().check(boom, "c", "説明", _ -> true).build();
            assertThatThrownBy(() -> spec.newSession().validate(new Item(null, null, null)))
                    .isInstanceOf(ValidationRuleException.class).hasMessage("ルール c の判定が例外を投げました")
                    .hasCauseInstanceOf(IllegalStateException.class);
        }

        @Test
        void requiredの例外() {
            Field<Item, String> boom = Field.of("boom", "爆発", _ -> {
                throw new IllegalStateException("boom");
            });
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder().required(boom, "r", "説明").build();
            assertThatThrownBy(() -> spec.newSession().validate(new Item(null, null, null)))
                    .isInstanceOf(ValidationRuleException.class).hasMessage("ルール r の判定が例外を投げました");
        }

        @Test
        void ruleの判定の例外() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .rule("r", "説明", _ -> {
                        throw new IllegalStateException("boom");
                    })
                    .build();
            assertThatThrownBy(() -> spec.newSession().validate(new Item(null, null, null)))
                    .isInstanceOf(ValidationRuleException.class).hasMessage("ルール r の判定が例外を投げました");
        }

        @Test
        void ruleの項目の取り出しの例外() {
            Field<Item, String> boom = Field.of("boom", "爆発", _ -> {
                throw new IllegalStateException("boom");
            });
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder().rule("r", "説明", _ -> true).on(boom).build();
            assertThatThrownBy(() -> spec.newSession().validate(new Item(null, null, null)))
                    .isInstanceOf(ValidationRuleException.class).hasMessage("ルール r の項目の取り出しが例外を投げました")
                    .hasCauseInstanceOf(IllegalStateException.class);
        }

        @Test
        void 重複のキーの取り出しの例外() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .unique("u", "説明", _ -> {
                        throw new IllegalStateException("boom");
                    })
                    .build();
            assertThatThrownBy(() -> spec.newSession().validate(new Item(null, null, null)))
                    .isInstanceOf(ValidationRuleException.class).hasMessage("ルール u の判定が例外を投げました");
        }

        @Test
        void 条件の例外() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .when("区分が A", _ -> {
                        throw new IllegalStateException("boom");
                    }, b -> b.required(CODE, "r", "説明"))
                    .build();
            assertThatThrownBy(() -> spec.newSession().validate(new Item(null, null, null)))
                    .isInstanceOf(ValidationRuleException.class).hasMessage("条件「区分が A」の判定が例外を投げました")
                    .hasCauseInstanceOf(IllegalStateException.class);
        }

        @Test
        void Errorは包まない() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .check(CODE, "c", "説明", _ -> {
                        throw new AssertionError("boom");
                    })
                    .build();
            assertThatThrownBy(() -> spec.newSession().validate(new Item("A", null, null)))
                    .isInstanceOf(AssertionError.class).hasMessage("boom");
        }

        @Test
        void 例外の後もセッションの覚えたキーは変わらない() {
            ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                    .unique(CODE, "u", "重複しないこと")
                    .when("区分が boom", i -> {
                        if ("boom".equals(i.kind())) {
                            throw new IllegalStateException("boom");
                        }
                        return false;
                    }, b -> b.required(NAME, "r", "説明"))
                    .build();
            ValidationSession<Item> session = spec.newSession();
            assertThatThrownBy(() -> session.validate(new Item("X", null, "boom")))
                    .isInstanceOf(ValidationRuleException.class);
            // 例外を投げた対象のキーは覚えていない
            assertThat(session.validate(new Item("X", null, null))).isEmpty();
            assertThat(ids(session.validate(new Item("X", null, null)))).containsExactly("u");
            assertThatCode(() -> session.validate(new Item("Y", null, null))).doesNotThrowAnyException();
        }
    }
}
