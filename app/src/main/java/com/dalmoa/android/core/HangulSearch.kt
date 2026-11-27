package com.dalmoa.android.core

private const val CHOSEONG = "ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ"
private const val HANGUL_BASE = '가'
private const val HANGUL_LAST = '힣'
// 한글 음절은 초성 하나당 중성 21 x 종성 28 = 588개씩 배치되어 있음
private const val SYLLABLES_PER_CHOSEONG = 588

// 검색어 글자가 초성(ㄱ~ㅎ)이면 대상 음절의 초성과 비교하고, 아니면 글자 그대로 비교
private fun charMatches(target: Char, query: Char): Boolean {
    if (target == query) return true
    if (query !in CHOSEONG || target !in HANGUL_BASE..HANGUL_LAST) return false
    return CHOSEONG[(target - HANGUL_BASE) / SYLLABLES_PER_CHOSEONG] == query
}

// "ㄴㅍㄹㅅ", "넷ㅍ", "플릭" 처럼 초성과 완성 글자를 섞어 입력해도 부분 일치로 검색 (공백, 영문 대소문자 무시)
fun matchesHangulQuery(target: String, query: String): Boolean {
    val t = target.replace(" ", "").lowercase()
    val q = query.replace(" ", "").lowercase()
    if (q.isEmpty()) return true
    return (0..t.length - q.length).any { start ->
        q.indices.all { i -> charMatches(t[start + i], q[i]) }
    }
}
