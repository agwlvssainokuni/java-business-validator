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

/** 検査の定義の要素。ルールか、条件付きのまとまり。 */
sealed interface Node<T> permits Rule, Node.When {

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

        When<T> withFields(List<Field<T, ?>> newFields) {
            return new When<>(description, condition, newFields, children);
        }
    }
}
