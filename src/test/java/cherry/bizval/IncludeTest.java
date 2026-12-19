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

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

/** 定義の組み込み（{@link ValidationSpecBuilder#include}）。 */
@SuppressWarnings("NonAsciiCharacters") // 試験メソッド名に日本語を使う
class IncludeTest {

    record Item(@Nullable String code, @Nullable String name) {}

    static final Field<Item, String> CODE = Field.of("code", "コード", Item::code);
    static final Field<Item, String> NAME = Field.of("name", "名前", Item::name);

    @SuppressWarnings({"NullAway", "DataFlowIssue"}) // code は on(CODE) で null でないときだけ条件を評価する
    static final ValidationSpec<Item> COMMON = ValidationSpec.<Item>builder()
            .required(CODE, "code.required", "必須")
            .check(CODE, "code.length", "3 文字であること", c -> c.length() == 3)
            .when("コードが A で始まる", i -> i.code().startsWith("A"), b -> b
                    .required(NAME, "name.required", "必須"))
            .on(CODE)
            .unique(CODE, "code.unique", "重複しないこと")
            .build();

    static List<String> ids(List<Violation> violations) {
        return violations.stream().map(Violation::ruleId).toList();
    }

    @Test
    void その位置で評価する() {
        ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                .rule("before", "前", _ -> false)
                .include(COMMON)
                .rule("after", "後", _ -> false)
                .build();
        ValidationSession<Item> session = spec.newSession();
        assertThat(ids(session.validate(new Item("ABC", null))))
                .containsExactly("before", "name.required", "after");
    }

    @Test
    void 失敗した項目と重複の状態を共有する() {
        ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                .include(COMMON)
                .check(CODE, "code.upper", "大文字であること", c -> c.equals(c.toUpperCase(java.util.Locale.ROOT)))
                .build();
        ValidationSession<Item> session = spec.newSession();
        // 組み込んだルールのエラーで、後のルールを評価しない
        assertThat(ids(session.validate(new Item("ab", null)))).containsExactly("code.length");
        assertThat(session.validate(new Item("XYZ", null))).isEmpty();
        assertThat(ids(session.validate(new Item("XYZ", null)))).containsExactly("code.unique");
    }

    @Test
    void ルールの説明に並ぶ() {
        ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                .when("外", _ -> true, b -> b.include(COMMON))
                .build();
        assertThat(spec.rules()).extracting(RuleDescriptor::id, RuleDescriptor::conditions).containsExactly(
                org.assertj.core.groups.Tuple.tuple("code.required", List.of("外")),
                org.assertj.core.groups.Tuple.tuple("code.length", List.of("外")),
                org.assertj.core.groups.Tuple.tuple("name.required", List.of("外", "コードが A で始まる")),
                org.assertj.core.groups.Tuple.tuple("code.unique", List.of("外")));
    }

    @Test
    void IDの重なり() {
        assertThatThrownBy(() -> ValidationSpec.<Item>builder().required(NAME, "name.required", "必須").include(COMMON))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("ルールの ID が重なっています: name.required");
        assertThatThrownBy(() -> ValidationSpec.<Item>builder().include(COMMON).include(COMMON))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("ルールの ID が重なっています: code.required");
        // 組み込んだあとに同じ ID のルールを加える
        assertThatThrownBy(() -> ValidationSpec.<Item>builder().include(COMMON).required(NAME, "code.unique", "必須"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("ルールの ID が重なっています: code.unique");
    }

    @Test
    void 入れ子の組み込みのIDも重なりを検出する() {
        ValidationSpec<Item> outer = ValidationSpec.<Item>builder()
                .include(COMMON)
                .required(NAME, "outer.name", "必須")
                .build();
        assertThatThrownBy(() -> ValidationSpec.<Item>builder().required(CODE, "code.unique", "必須").include(outer))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("ルールの ID が重なっています: code.unique");
        assertThat(ValidationSpec.<Item>builder().include(outer).build().rules()).extracting(RuleDescriptor::id)
                .containsExactly("code.required", "code.length", "name.required", "code.unique", "outer.name");
    }

    @Test
    void 重なりで失敗したら何も加えない() {
        ValidationSpecBuilder<Item> builder = ValidationSpec.<Item>builder().required(NAME, "name.required", "必須");
        assertThatThrownBy(() -> builder.include(COMMON)).isInstanceOf(IllegalArgumentException.class);
        // code.required は加わっていない
        ValidationSpec<Item> spec = builder.required(CODE, "code.required", "必須").build();
        assertThat(spec.rules()).extracting(RuleDescriptor::id).containsExactly("name.required", "code.required");
    }

    @Test
    @SuppressWarnings({"NullAway", "DataFlowIssue"}) // null を渡したときの例外を確かめるため
    void 組み込みの後の修飾とnull() {
        ValidationSpecBuilder<Item> builder = ValidationSpec.<Item>builder().include(COMMON);
        assertThatThrownBy(builder::warning)
                .isInstanceOf(IllegalStateException.class).hasMessage("直前がルールではありません");
        assertThatThrownBy(() -> builder.on(CODE))
                .isInstanceOf(IllegalStateException.class).hasMessage("直前がルールではありません");
        assertThatThrownBy(() -> builder.include(null))
                .isInstanceOf(NullPointerException.class).hasMessage("spec");
    }
}
