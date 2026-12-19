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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * 1 回の実行の検査。重複の検査（{@code unique}）のために、エラーなしで検査を終えた対象のキーを覚える。
 *
 * <p>スレッドセーフではない。1 回の実行の中で、対象を 1 件ずつ順に検査する。
 *
 * @param <T> 検査の対象の型
 */
public final class ValidationSession<T> {

    private final List<Node<T>> nodes;
    /** 重複のルールごとの、エラーなしで検査を終えた対象のキー。 */
    private final Map<String, Set<Object>> seenKeys = new HashMap<>();

    ValidationSession(List<Node<T>> nodes) {
        this.nodes = nodes;
    }

    /**
     * 対象を検査する。
     *
     * <p>エラーがなければ、重複のルールのキーを覚える（警告だけなら覚える）。
     *
     * @param target 検査の対象
     * @return 違反の一覧（評価した順）。違反がなければ空
     * @throws NullPointerException 対象が {@code null} の場合
     * @throws ValidationRuleException ルールの判定や条件が例外を投げた場合
     */
    public List<Violation> validate(T target) {
        Objects.requireNonNull(target, "target");
        Evaluation evaluation = new Evaluation(target);
        evaluation.walk(nodes);
        evaluation.evaluateUniques();
        if (!Violation.hasErrors(evaluation.violations)) {
            evaluation.uniqueKeys.forEach((ruleId, key) -> seenKeys.computeIfAbsent(ruleId, _ -> new HashSet<>()).add(key));
        }
        return List.copyOf(evaluation.violations);
    }

    /** 1 件の対象の評価の状態。 */
    private final class Evaluation {

        private final T target;
        private final List<Violation> violations = new ArrayList<>();
        /** エラーが出た項目。 */
        private final Set<String> failedFields = new HashSet<>();
        /** 評価を後回しにした重複のルール（条件が成り立ったもの）。 */
        private final List<Rule<T>> uniques = new ArrayList<>();
        /** 重複のルールごとの、この対象のキー。 */
        private final Map<String, Object> uniqueKeys = new HashMap<>();

        Evaluation(T target) {
            this.target = target;
        }

        void walk(List<Node<T>> children) {
            for (Node<T> node : children) {
                switch (node) {
                    case Rule<T> rule when rule.kind == RuleKind.UNIQUE -> uniques.add(rule);
                    case Rule<T> rule -> evaluate(rule);
                    case Node.When<T> when -> {
                        if (test(when)) {
                            walk(when.children());
                        }
                    }
                    case Node.Group<T> group -> walk(group.children());
                    case Nested<T, ?> nested -> evaluate(nested);
                }
            }
        }

        void evaluateUniques() {
            for (Rule<T> rule : uniques) {
                if (skipped(rule)) {
                    continue;
                }
                Object key = rule.probe(target).value();
                if (key == null) {
                    continue;
                }
                uniqueKeys.put(rule.id, key);
                if (seenKeys.getOrDefault(rule.id, Set.of()).contains(key)) {
                    report(rule, key);
                }
            }
        }

        private boolean test(Node.When<T> when) {
            if (when.fields().stream().anyMatch(field -> failedFields.contains(field.name()))) {
                return false;
            }
            try {
                if (when.fields().stream().anyMatch(field -> field.get(target) == null)) {
                    return false;
                }
            } catch (RuntimeException e) {
                throw new ValidationRuleException("条件「" + when.description() + "」の項目の取り出しが例外を投げました", e);
            }
            try {
                return when.condition().test(target);
            } catch (RuntimeException e) {
                throw new ValidationRuleException("条件「" + when.description() + "」の判定が例外を投げました", e);
            }
        }

        private void evaluate(Rule<T> rule) {
            if (skipped(rule)) {
                return;
            }
            if (rule.kind == RuleKind.RULE && rule.anyFieldNull(target)) {
                return;
            }
            Rule.Outcome outcome = rule.probe(target);
            if (!outcome.passed()) {
                report(rule, outcome.value());
            }
        }

        private void evaluate(Nested<T, ?> nested) {
            if (failedFields.contains(nested.field.name())) {
                return;
            }
            List<Violation> found = nested.validate(target);
            violations.addAll(found);
            if (Violation.hasErrors(found)) {
                failedFields.add(nested.field.name());
            }
        }

        private boolean skipped(Rule<T> rule) {
            return rule.fields.stream().anyMatch(field -> failedFields.contains(field.name()));
        }

        private void report(Rule<T> rule, @Nullable Object value) {
            Violation violation = rule.violation(value);
            violations.add(violation);
            if (violation.isError()) {
                failedFields.addAll(violation.fields());
            }
        }
    }
}
