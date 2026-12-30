package com.kingzcheung.xime.service

import com.kingzcheung.xime.rime.RimeCandidate

data class CandidateState(
    val candidates: List<String> = emptyList(),
    val candidateComments: List<String> = emptyList(),
    val inputText: String = "",
    val preeditText: String = "",
    val isComposing: Boolean = false,
    val hasNextPage: Boolean = false,
    val hasPrevPage: Boolean = false,
    val associationCandidates: List<String> = emptyList(),
    /** 本地词库联想匹配到的上文前缀：选中候选时只补候选去掉该前缀的缺失部分。 */
    val associationPrefix: String = "",
    val pendingEnglishText: String = "",
    val isShowingRecentClipboard: Boolean = false,
    /** 当前宿主是否支持英文候选的"回删替换"（终端等受限宿主为 false，不展示英文候选）。 */
    val englishReplaceSupported: Boolean = true,
    /** 候选词变换映射（插件 candidate_transform 能力）：与 [candidates] 平行；
     *  空列表 = 纯引擎语义（显示 index 即引擎 index）。见 CandidateAction。 */
    val candidateActions: List<CandidateAction> = emptyList(),
    /** 跨页全量候选（仅候选展开态时由服务层填充，供本地分页与单字筛选）。
     *  空列表 = 未填充或引擎无候选。全局索引用于 selectCandidateByGlobalIndex。 */
    val expandedCandidates: List<RimeCandidate> = emptyList(),
    /** 与 [expandedCandidates] 平行的上屏动作（引擎引用 / 外部纠错候选）。空 = 纯引擎语义。 */
    val expandedActions: List<CandidateAction> = emptyList(),
    /** 编码显示串中的光标偏移（字符，-1 = 末尾/非编辑态）。
     *  全键盘组合态滑动编辑时由服务层从 editingCaretPos 映射（快照比对自愈），供气泡竖线与输入框光标。 */
    val preeditCaretPos: Int = -1,
) {
    /** 联想候选实际要追加到屏幕的文本：本地联想只补缺失后缀，模型/英文联想保持整词上屏。 */
    fun associationCommitText(candidate: String): String {
        val prefix = associationPrefix
        return if (prefix.isNotEmpty() && candidate.length > prefix.length && candidate.startsWith(prefix)) {
            candidate.removePrefix(prefix)
        } else {
            candidate
        }
    }

    /** 退出当前联想（清空联想候选及匹配前缀）。 */
    fun withoutAssociation(): CandidateState =
        if (associationCandidates.isEmpty() && associationPrefix.isEmpty()) this
        else copy(associationCandidates = emptyList(), associationPrefix = "")
}
