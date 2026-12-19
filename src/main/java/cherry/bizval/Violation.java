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
import java.util.Objects;

/**
 * 違反。
 *
 * <p>対象の位置（CSV の行番号など）は持たない。位置は呼び出し側が結びつける。
 *
 * @param ruleId ルールの ID（テストや集計ではメッセージではなく ID で照合する）
 * @param fields 違反に関わる項目名（項目に結びつかないルールでは空）
 * @param severity 重さ
 * @param message メッセージ
 */
public record Violation(String ruleId, List<String> fields, Severity severity, String message) {

    /** 違反を作る。 */
    public Violation {
        Objects.requireNonNull(ruleId, "ruleId");
        fields = List.copyOf(fields);
        Objects.requireNonNull(severity, "severity");
        Objects.requireNonNull(message, "message");
    }

    /**
     * エラーかどうか。
     *
     * @return 重さが {@link Severity#ERROR} なら true
     */
    public boolean isError() {
        return severity == Severity.ERROR;
    }

    /**
     * 違反の一覧にエラーが含まれるかどうか。
     *
     * @param violations 違反の一覧
     * @return エラーが 1 件以上あれば true
     */
    public static boolean hasErrors(List<Violation> violations) {
        return violations.stream().anyMatch(Violation::isError);
    }
}
