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

import cherry.bizval.Violation;
import java.util.List;

/** 違反の照合の入口。 */
public final class ViolationAssertions {

    private ViolationAssertions() {
    }

    /**
     * 違反の一覧を照合する。
     *
     * @param actual 違反の一覧（{@link cherry.bizval.ValidationSession#validate} の結果）
     * @return 照合
     */
    public static ViolationsAssert assertThatViolations(List<Violation> actual) {
        return new ViolationsAssert(actual);
    }

    /**
     * 違反を照合する。
     *
     * @param actual 違反
     * @return 照合
     */
    public static ViolationAssert assertThatViolation(Violation actual) {
        return new ViolationAssert(actual);
    }
}
