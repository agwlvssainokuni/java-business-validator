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

import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

@SuppressWarnings("NonAsciiCharacters") // 試験メソッド名に日本語を使う
class RuleTableTest {

    record Item(@Nullable String code, @Nullable String name) {}

    static final Field<Item, String> CODE = Field.of("code", "コード", Item::code);
    static final Field<Item, String> NAME = Field.of("name", "名前", Item::name);

    @Test
    void Markdownの表にする() {
        ValidationSpec<Item> spec = ValidationSpec.<Item>builder()
                .check(CODE, "code.length", "3 文字であること", c -> c.length() == 3)
                .rule("code-name", "コードと名前が|対応すること", _ -> true).on(CODE, NAME).warning()
                .when("外", _ -> true, o -> o
                        .when("内", _ -> true, i -> i
                                .required(NAME, "name.required", "名前が\n必須")))
                .unique(CODE, "code.unique", "重複しないこと")
                .build();
        assertThat(RuleTable.markdown(spec.rules())).isEqualTo("""
                | ID | 種類 | 項目 | 条件 | 説明 | 重さ |
                |---|---|---|---|---|---|
                | code.length | 値 | コード |  | 3 文字であること | エラー |
                | code-name | 関係 | コード・名前 |  | コードと名前が\\|対応すること | 警告 |
                | name.required | 必須 | 名前 | 外 > 内 | 名前が 必須 | エラー |
                | code.unique | 重複 | コード |  | 重複しないこと | エラー |
                """);
    }

    @Test
    void ルールがなければ見出しだけ() {
        assertThat(RuleTable.markdown(List.of())).isEqualTo("""
                | ID | 種類 | 項目 | 条件 | 説明 | 重さ |
                |---|---|---|---|---|---|
                """);
    }
}
