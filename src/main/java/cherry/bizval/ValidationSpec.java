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

import java.util.ArrayList;
import java.util.List;

/**
 * 検査の定義。不変で、共有してよい。
 *
 * <p>{@link #builder()} で組み立て、{@link #newSession()} で 1 回の実行の検査を始める。
 * 実行ごとに変わる値（業務日付、先読みしたマスタなど）は、組み立てるときにルールへ取り込む。
 *
 * <h2>評価の規則</h2>
 * <ol>
 *   <li>ルールは宣言した順に評価する。ただし、重複のルール（{@code unique}）は、ほかのルールのあとに評価する。
 *   <li>ある項目にエラーが出たら、その項目に関わる後のルールは評価しない（連鎖したエラーを出さない）。警告ではそうしない。
 *   <li>値が {@code null} の項目のルールは評価しない（{@code required} を除く）。
 *   <li>{@code when} の条件が成り立たなければ、中のルールは評価しない。
 *   <li>判定や条件が例外を投げたら、プログラムの誤りとして {@link ValidationRuleException} を投げる。
 * </ol>
 *
 * @param <T> 検査の対象の型
 */
public final class ValidationSpec<T> {

    private final List<Node<T>> nodes;

    ValidationSpec(List<Node<T>> nodes) {
        this.nodes = List.copyOf(nodes);
    }

    /** 定義の要素（{@link ValidationSpecBuilder#include} で組み込むため）。 */
    List<Node<T>> nodes() {
        return nodes;
    }

    /**
     * 検査の定義を組み立てる Builder を返す。
     *
     * @param <T> 検査の対象の型
     * @return Builder
     */
    public static <T> ValidationSpecBuilder<T> builder() {
        return new ValidationSpecBuilder<>();
    }

    /**
     * 1 回の実行の検査を始める。セッションは、重複の検査のために、検査した対象のキーを覚える。
     *
     * @return セッション
     */
    public ValidationSession<T> newSession() {
        return new ValidationSession<>(nodes);
    }

    /**
     * ルールの説明を、宣言した順に返す（業務チェックの一覧を作るため）。
     *
     * @return ルールの説明
     */
    public List<RuleDescriptor> rules() {
        List<RuleDescriptor> result = new ArrayList<>();
        describe(nodes, List.of(), result);
        return List.copyOf(result);
    }

    private static <T> void describe(List<Node<T>> nodes, List<String> conditions, List<RuleDescriptor> result) {
        for (Node<T> node : nodes) {
            switch (node) {
                case Rule<T> rule -> result.add(rule.describe(conditions));
                case Node.When<T> when -> {
                    List<String> nested = new ArrayList<>(conditions);
                    nested.add(when.description());
                    describe(when.children(), nested, result);
                }
                case Node.Group<T> group -> describe(group.children(), conditions, result);
                case Nested<T, ?> nested -> result.addAll(nested.describe(conditions));
            }
        }
    }
}
