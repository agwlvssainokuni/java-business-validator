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
 * 業務チェックのフレームワーク。
 *
 * <p>検査の定義（{@link cherry.bizval.ValidationSpec}）を Builder で組み立て、1 回の実行ごとのセッション
 * （{@link cherry.bizval.ValidationSession}）で対象を検査して、違反の一覧（{@link cherry.bizval.Violation}）を得る。
 * 違反は例外にせず返すので、呼び出し側は NG の対象を飛ばして処理を続けられる。
 *
 * <p>このパッケージは JDK と JSpecify だけに依存する（{@code ArchitectureTest} で検査する）。
 */
@NullMarked
package cherry.bizval;

import org.jspecify.annotations.NullMarked;
