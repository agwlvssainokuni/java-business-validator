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

/**
 * ルールの説明。{@link ValidationSpec#rules()} が返す（業務チェックの一覧を作るため）。
 *
 * @param id ルールの ID
 * @param kind ルールの種類
 * @param fields 関わる項目の表示名
 * @param conditions ルールを評価する条件（{@code when} の説明。外側から順に。条件がなければ空）
 * @param description ルールの説明
 * @param severity 重さ
 */
public record RuleDescriptor(
        String id, RuleKind kind, List<String> fields, List<String> conditions, String description, Severity severity) {

    /** 説明を作る。 */
    public RuleDescriptor {
        fields = List.copyOf(fields);
        conditions = List.copyOf(conditions);
    }
}
