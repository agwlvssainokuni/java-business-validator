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

import java.util.List;

/**
 * ルールの説明（{@link ValidationSpec#rules()}）を、業務チェックの一覧の表にする。設計書や {@code help} の出力に使う。
 *
 * <pre>{@code
 * String table = RuleTable.markdown(spec.rules());
 * }</pre>
 */
public final class RuleTable {

    private RuleTable() {
    }

    /**
     * Markdown の表にする。列は ID・種類・項目・条件・説明・重さ。行は {@code rules} の順。
     *
     * <ul>
     *   <li>種類は {@code 値}（{@link RuleKind#CHECK}）・{@code 関係}（{@link RuleKind#RULE}）・{@code 必須}・{@code 重複}。
     *   <li>項目は表示名を {@code ・} でつなぐ。条件は {@code when} の説明を外側から {@code  > } でつなぐ。
     *   <li>重さは {@code エラー}・{@code 警告}。
     *   <li>セルの中の {@code |} は {@code \|} に、改行は空白にする。
     * </ul>
     *
     * @param rules ルールの説明
     * @return 表（最後に改行を付ける）
     */
    public static String markdown(List<RuleDescriptor> rules) {
        StringBuilder sb = new StringBuilder();
        sb.append("| ID | 種類 | 項目 | 条件 | 説明 | 重さ |\n");
        sb.append("|---|---|---|---|---|---|\n");
        for (RuleDescriptor rule : rules) {
            sb.append("| ").append(cell(rule.id()))
                    .append(" | ").append(kind(rule.kind()))
                    .append(" | ").append(cell(String.join("・", rule.fields())))
                    .append(" | ").append(cell(String.join(" > ", rule.conditions())))
                    .append(" | ").append(cell(rule.description()))
                    .append(" | ").append(severity(rule.severity()))
                    .append(" |\n");
        }
        return sb.toString();
    }

    private static String kind(RuleKind kind) {
        return switch (kind) {
            case CHECK -> "値";
            case RULE -> "関係";
            case REQUIRED -> "必須";
            case UNIQUE -> "重複";
        };
    }

    private static String severity(Severity severity) {
        return switch (severity) {
            case ERROR -> "エラー";
            case WARNING -> "警告";
        };
    }

    private static String cell(String text) {
        return text.replace("|", "\\|").replaceAll("\\R", " ");
    }
}
