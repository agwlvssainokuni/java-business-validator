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
import java.util.Objects;
import org.assertj.core.api.AbstractAssert;
import org.jspecify.annotations.Nullable;

/** 違反の照合。 */
public final class ViolationAssert extends AbstractAssert<ViolationAssert, Violation> {

    ViolationAssert(Violation actual) {
        super(actual, ViolationAssert.class);
    }

    /**
     * ルールの ID。
     *
     * @param ruleId ルールの ID
     * @return この照合
     */
    public ViolationAssert hasRuleId(String ruleId) {
        isNotNull();
        if (!actual.ruleId().equals(ruleId)) {
            failWithMessage("ルールの ID が %s であることを期待しましたが、%s でした", ruleId, actual.ruleId());
        }
        return this;
    }

    /**
     * 違反に関わる項目名が、この順でちょうどこれだけであること。
     *
     * @param fields 項目名
     * @return この照合
     */
    public ViolationAssert hasFields(String... fields) {
        isNotNull();
        List<String> expected = Arrays.asList(fields);
        if (!actual.fields().equals(expected)) {
            failWithMessage("ルール %s の項目が %s であることを期待しましたが、%s でした",
                    actual.ruleId(), expected, actual.fields());
        }
        return this;
    }

    /**
     * エラーであること。
     *
     * @return この照合
     */
    public ViolationAssert isError() {
        return hasSeverity(Severity.ERROR);
    }

    /**
     * 警告であること。
     *
     * @return この照合
     */
    public ViolationAssert isWarning() {
        return hasSeverity(Severity.WARNING);
    }

    /**
     * 重さ。
     *
     * @param severity 重さ
     * @return この照合
     */
    public ViolationAssert hasSeverity(Severity severity) {
        isNotNull();
        if (actual.severity() != severity) {
            failWithMessage("ルール %s の重さが %s であることを期待しましたが、%s でした",
                    actual.ruleId(), severity, actual.severity());
        }
        return this;
    }

    /**
     * 違反の値（{@code equals} で比べる）。
     *
     * @param value 値
     * @return この照合
     */
    public ViolationAssert hasValue(@Nullable Object value) {
        isNotNull();
        if (!Objects.equals(actual.value(), value)) {
            failWithMessage("ルール %s の値が %s であることを期待しましたが、%s でした",
                    actual.ruleId(), value, actual.value());
        }
        return this;
    }

    /**
     * メッセージ（メッセージそのものを確かめたいときだけ使う。ふつうはルールの ID で照合する）。
     *
     * @param message メッセージ
     * @return この照合
     */
    public ViolationAssert hasMessage(String message) {
        isNotNull();
        if (!actual.message().equals(message)) {
            failWithMessage("ルール %s のメッセージが「%s」であることを期待しましたが、「%s」でした",
                    actual.ruleId(), message, actual.message());
        }
        return this;
    }

    static String describe(Violation v) {
        return v.ruleId() + v.fields() + "(" + v.severity() + "): " + v.message();
    }
}
