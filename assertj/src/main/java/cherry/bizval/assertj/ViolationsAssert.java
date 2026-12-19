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

import cherry.bizval.Severity;
import cherry.bizval.Violation;
import java.util.Arrays;
import java.util.List;
import org.assertj.core.api.AbstractAssert;

/** 違反の一覧の照合。ルールの ID で照合する。 */
public final class ViolationsAssert extends AbstractAssert<ViolationsAssert, List<Violation>> {

    ViolationsAssert(List<Violation> actual) {
        super(actual, ViolationsAssert.class);
    }

    /**
     * 違反がないこと。
     *
     * @return この照合
     */
    public ViolationsAssert hasNoViolations() {
        isNotNull();
        if (!actual.isEmpty()) {
            failWithMessage("違反がないことを期待しましたが、違反がありました: %s", describe(actual));
        }
        return this;
    }

    /**
     * エラーがないこと（警告はあってよい。対象を処理できること）。
     *
     * @return この照合
     */
    public ViolationsAssert hasNoErrors() {
        isNotNull();
        if (Violation.hasErrors(actual)) {
            failWithMessage("エラーがないことを期待しましたが、エラーがありました: %s", describe(errorsOf(actual)));
        }
        return this;
    }

    /**
     * エラーが 1 件以上あること（対象を処理しないこと）。
     *
     * @return この照合
     */
    public ViolationsAssert hasErrors() {
        isNotNull();
        if (!Violation.hasErrors(actual)) {
            failWithMessage("エラーがあることを期待しましたが、エラーがありませんでした: %s", describe(actual));
        }
        return this;
    }

    /**
     * 違反のルールの ID が、この順でちょうどこれだけであること。
     *
     * @param ruleIds ルールの ID
     * @return この照合
     */
    public ViolationsAssert containsExactlyRuleIds(String... ruleIds) {
        isNotNull();
        List<String> expected = Arrays.asList(ruleIds);
        if (!ruleIdsOf(actual).equals(expected)) {
            failWithMessage("違反のルールの ID が %s であることを期待しましたが、%s でした: %s",
                    expected, ruleIdsOf(actual), describe(actual));
        }
        return this;
    }

    /**
     * 違反のルールの ID に、これらが含まれること（順と、ほかの違反は問わない）。
     *
     * @param ruleIds ルールの ID
     * @return この照合
     */
    public ViolationsAssert containsRuleIds(String... ruleIds) {
        isNotNull();
        List<String> ids = ruleIdsOf(actual);
        List<String> missing = Arrays.stream(ruleIds).filter(id -> !ids.contains(id)).toList();
        if (!missing.isEmpty()) {
            failWithMessage("違反のルールの ID に %s が含まれることを期待しましたが、ありませんでした: %s",
                    missing, describe(actual));
        }
        return this;
    }

    /**
     * 違反のルールの ID に、これらが含まれないこと。
     *
     * @param ruleIds ルールの ID
     * @return この照合
     */
    public ViolationsAssert doesNotContainRuleIds(String... ruleIds) {
        isNotNull();
        List<String> ids = ruleIdsOf(actual);
        List<String> found = Arrays.stream(ruleIds).filter(ids::contains).toList();
        if (!found.isEmpty()) {
            failWithMessage("違反のルールの ID に %s が含まれないことを期待しましたが、ありました: %s",
                    found, describe(actual));
        }
        return this;
    }

    /**
     * エラーの違反だけに絞って照合する。
     *
     * @return エラーの違反の照合
     */
    public ViolationsAssert errors() {
        isNotNull();
        return new ViolationsAssert(errorsOf(actual));
    }

    /**
     * 警告の違反だけに絞って照合する。
     *
     * @return 警告の違反の照合
     */
    public ViolationsAssert warnings() {
        isNotNull();
        return new ViolationsAssert(actual.stream().filter(v -> v.severity() == Severity.WARNING).toList());
    }

    /**
     * ルールの ID の違反を照合する。その ID の違反がちょうど 1 件あること。
     *
     * @param ruleId ルールの ID
     * @return 違反の照合
     */
    public ViolationAssert violation(String ruleId) {
        isNotNull();
        List<Violation> found = actual.stream().filter(v -> v.ruleId().equals(ruleId)).toList();
        if (found.size() != 1) {
            failWithMessage("ルール %s の違反がちょうど 1 件あることを期待しましたが、%d 件でした: %s",
                    ruleId, found.size(), describe(actual));
        }
        return new ViolationAssert(found.getFirst());
    }

    private static List<Violation> errorsOf(List<Violation> violations) {
        return violations.stream().filter(Violation::isError).toList();
    }

    private static List<String> ruleIdsOf(List<Violation> violations) {
        return violations.stream().map(Violation::ruleId).toList();
    }

    static String describe(List<Violation> violations) {
        return violations.stream().map(ViolationAssert::describe).toList().toString();
    }
}
