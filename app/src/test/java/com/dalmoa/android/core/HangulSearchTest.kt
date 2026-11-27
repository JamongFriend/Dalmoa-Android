package com.dalmoa.android.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HangulSearchTest {

    @Test
    fun 초성만_입력해도_검색된다() {
        assertTrue(matchesHangulQuery("넷플릭스", "ㄴㅍㄹㅅ"))
        assertTrue(matchesHangulQuery("유튜브 프리미엄", "ㅍㄹㅁ"))
        assertFalse(matchesHangulQuery("넷플릭스", "ㄴㅌ"))
    }

    @Test
    fun 초성과_완성글자를_섞어도_검색된다() {
        assertTrue(matchesHangulQuery("넷플릭스", "넷ㅍ"))
        assertTrue(matchesHangulQuery("넷플릭스", "플릭"))
        assertFalse(matchesHangulQuery("넷플릭스", "넷ㄹ"))
    }

    @Test
    fun 공백과_영문_대소문자는_무시한다() {
        assertTrue(matchesHangulQuery("유튜브 프리미엄", "유튜브프리"))
        assertTrue(matchesHangulQuery("ChatGPT Plus", "chatgpt"))
        assertTrue(matchesHangulQuery("넷플릭스", ""))
        assertFalse(matchesHangulQuery("멜론", "멜론뮤직"))
    }
}
