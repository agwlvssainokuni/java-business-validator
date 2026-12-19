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
import java.util.function.Predicate;

/** 検査の定義の要素。ルールか、条件付きのまとまりか、組み込んだ定義のまとまりか、子の対象の検査。 */
@SuppressWarnings("unused") // T は要素が検査する対象の型。permits の型どうしを結びつける
sealed interface Node<T> permits Rule, Node.When, Node.Group, Nested {

    /**
     * 条件付きのまとまり。条件が成り立つときだけ、中の要素を評価する。
     *
     * @param description 条件の説明
     * @param condition 条件
     * @param fields 条件に関わる項目（どれかが失敗した項目か、値が null なら、まとまりを評価しない）
     * @param children 中の要素
     */
    record When<T>(String description, Predicate<? super T> condition, List<Field<T, ?>> fields,
            List<Node<T>> children) implements Node<T> {

        public When {
            fields = List.copyOf(fields);
            children = List.copyOf(children);
        }

        @SuppressWarnings("NullableProblems") // 項目の一覧の受け渡しを IntelliJ が誤検知する（NullAway の JSpecify モードでは問題ない）
        When<T> withFields(List<Field<T, ?>> newFields) {
            return new When<>(description, condition, newFields, children);
        }
    }

    /**
     * 組み込んだ定義のまとまり（{@code include}）。中の要素を、その位置で評価する。
     *
     * @param children 中の要素
     */
    record Group<T>(List<Node<T>> children) implements Node<T> {

        public Group {
            children = List.copyOf(children);
        }
    }

    /**
     * 要素の中のルールの ID を、宣言した順に集める。
     *
     * @param nodes 要素
     * @param ids ルールの ID を加える先
     */
    static <T> void collectIds(List<Node<T>> nodes, List<String> ids) {
        for (Node<T> node : nodes) {
            switch (node) {
                case Rule<T> rule -> ids.add(rule.id);
                case When<T> when -> collectIds(when.children(), ids);
                case Group<T> group -> collectIds(group.children(), ids);
                case Nested<T, ?> nested -> nested.spec.rules().forEach(rule -> ids.add(nested.ruleId(rule.id())));
            }
        }
    }
}
