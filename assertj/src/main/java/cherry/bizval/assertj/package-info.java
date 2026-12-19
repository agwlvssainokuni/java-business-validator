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

/**
 * 違反（{@link cherry.bizval.Violation}）を AssertJ で照合するテストの補助。
 *
 * <p>違反はメッセージではなくルールの ID で照合する。
 *
 * <pre>{@code
 * import static cherry.bizval.assertj.ViolationAssertions.assertThatViolations;
 *
 * assertThatViolations(session.validate(order))
 *         .containsExactlyRuleIds("order-date.not-future", "amount.positive")
 *         .violation("amount.positive").isError().hasFields("amount").hasValue(BigDecimal.ZERO);
 * }</pre>
 */
@NullMarked
package cherry.bizval.assertj;

import org.jspecify.annotations.NullMarked;
