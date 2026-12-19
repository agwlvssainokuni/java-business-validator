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

/** 項目の組の重複（{@code unique(id, description, first, rest...)}）。 */
@SuppressWarnings("NonAsciiCharacters") // 試験メソッド名に日本語を使う
class UniqueFieldsTest {

    record Item(@Nullable String code, @Nullable Integer seq, @Nullable String name) {}

    static final Field<Item, String> CODE = Field.of("code", "コード", Item::code);
    static final Field<Item, Integer> SEQ = Field.of("seq", "連番", Item::seq);
    static final Field<Item, String> NAME = Field.of("name", "名前", Item::name);

    final ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
            .unique("code-seq.unique", "コードと連番の組が重複しないこと", CODE, SEQ)
            .build();

    @Test
    void 組が同じときだけ違反() {
        ValidationSession<Item> session = spec.newSession();
        assertThat(session.validate(new Item("A", 1, null))).isEmpty();
        assertThat(session.validate(new Item("A", 2, null))).isEmpty();
        assertThat(session.validate(new Item("B", 1, null))).isEmpty();
        assertThat(session.validate(new Item("A", 1, null))).containsExactly(new Violation("code-seq.unique",
                List.of("code", "seq"), Severity.ERROR, "コード・連番が条件（コードと連番の組が重複しないこと）に合いません: [A, 1]",
                List.of("A", 1)));
    }

    @Test
    void どれかがnullなら評価せず覚えない() {
        ValidationSession<Item> session = spec.newSession();
        assertThat(session.validate(new Item("A", null, null))).isEmpty();
        assertThat(session.validate(new Item("A", null, null))).isEmpty();
        assertThat(session.validate(new Item(null, 1, null))).isEmpty();
        assertThat(session.validate(new Item(null, 1, null))).isEmpty();
    }

    @Test
    void 項目1つでもよい() {
        ValidationSpec<Item> single = ValidationSpec.<Item>builder().unique("name.unique", "重複しないこと", NAME).build();
        ValidationSession<Item> session = single.newSession();
        session.validate(new Item(null, null, "N"));
        assertThat(session.validate(new Item(null, null, "N"))).extracting(Violation::value).containsExactly(List.of("N"));
    }

    @Test
    void 失敗した項目があれば評価しない() {
        ValidationSpec<Item> s = ValidationSpec.<Item>builder()
                .unique("code-seq.unique", "重複しないこと", CODE, SEQ)
                .check(SEQ, "seq.positive", "正の数であること", n -> n > 0)
                .build();
        ValidationSession<Item> session = s.newSession();
        assertThat(session.validate(new Item("A", 0, null))).extracting(Violation::ruleId).containsExactly("seq.positive");
    }

    @Test
    void 種類と説明() {
        assertThat(spec.rules()).containsExactly(new RuleDescriptor("code-seq.unique", RuleKind.UNIQUE,
                List.of("コード", "連番"), List.of(), "コードと連番の組が重複しないこと", Severity.ERROR));
        assertThatThrownBy(() -> ValidationSpec.<Item>builder().unique("u", "説明", CODE).on(SEQ))
                .isInstanceOf(IllegalStateException.class).hasMessage("ルール u には on(...) で項目を示せません");
    }

    @Test
    @SuppressWarnings({"NullAway", "DataFlowIssue"}) // null を渡したときの例外を確かめるため
    void 引数と例外() {
        ValidationSpecBuilder<Item> b = ValidationSpec.builder();
        assertThatThrownBy(() -> b.unique("u", "説明", (Field<Item, ?>) null))
                .isInstanceOf(NullPointerException.class).hasMessage("first");
        assertThatThrownBy(() -> b.unique("u", "説明", CODE, (Field<Item, ?>) null))
                .isInstanceOf(NullPointerException.class).hasMessage("rest");
        assertThatThrownBy(() -> b.unique(" ", "説明", CODE))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("ルールの ID が空です");
        Field<Item, String> boom = Field.of("boom", "爆発", _ -> {
            throw new IllegalStateException("boom");
        });
        ValidationSpec<Item> failing = ValidationSpec.<Item>builder().unique("u", "説明", CODE, boom).build();
        assertThatThrownBy(() -> failing.newSession().validate(new Item("A", 1, null)))
                .isInstanceOf(ValidationRuleException.class).hasMessage("ルール u の判定が例外を投げました");
    }
}
