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

/** ルールの種類。{@link RuleDescriptor#kind()} で、業務チェックの一覧に出す。 */
public enum RuleKind {

    /** 1 項目の値の検査（{@code check}）。値が null なら評価しない。 */
    CHECK,

    /** 対象全体の検査（{@code rule}。項目間の関係など）。関わる項目のどれかの値が null なら評価しない。 */
    RULE,

    /** 値があること（{@code required}）。 */
    REQUIRED,

    /** 検査した対象の間で、キーが重ならないこと（{@code unique}）。 */
    UNIQUE,
}
