package com.dalmoa.android.feature.subscribe

import com.dalmoa.android.adapter.toInfoText
import com.dalmoa.android.model.SubCategory
import com.dalmoa.android.model.SubscribePreset
import com.dalmoa.android.model.Term
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.Locale

// 프리셋 -> 화면 표시 문구 / 구독 등록 요청 변환, 서버 응답 파싱을 검증하는 순수 JVM 테스트
class SubscribePresetMappingTest {

    private val originalLocale = Locale.getDefault()

    @After
    fun restoreLocale() {
        Locale.setDefault(originalLocale)
    }

    private fun preset(
        name: String = "넷플릭스",
        price: Double = 13500.0,
        currency: String = "KRW",
        term: Term = Term.MONTH,
        subCategory: SubCategory = SubCategory.OTT,
        customCategoryTag: String? = null
    ) = SubscribePreset("CODE", name, price, currency, term, subCategory, customCategoryTag)

    private fun calendarOf(year: Int, month: Int, day: Int): Calendar =
        Calendar.getInstance().apply { set(year, month - 1, day) }

    // ---- 등록 요청 변환 ----

    @Test
    fun 프리셋_값을_그대로_담고_오늘_날짜로_등록_요청을_만든다() {
        val request = preset(
            name = "ChatGPT Plus", price = 20.0, currency = "USD",
            subCategory = SubCategory.ETC, customCategoryTag = "AI"
        ).toSubscribeRequest(calendarOf(2026, 3, 7))

        assertEquals("ChatGPT Plus", request.name)
        assertEquals(20.0, request.price, 0.0)
        assertEquals("USD", request.currency)
        assertEquals("2026-03-07", request.date)
        assertEquals(SubCategory.ETC, request.subCategory)
        assertEquals("AI", request.customCategoryTag)
        assertEquals(Term.MONTH, request.term)
    }

    @Test
    fun 연간_프리셋은_결제주기를_YEAR로_보낸다() {
        val request = preset(term = Term.YEAR, subCategory = SubCategory.GAME)
            .toSubscribeRequest(calendarOf(2026, 12, 31))

        assertEquals(Term.YEAR, request.term)
        assertEquals("2026-12-31", request.date)
    }

    @Test
    fun 기기_언어가_아랍어여도_날짜는_ASCII_숫자로_만든다() {
        // 기본 Locale 포맷을 쓰면 "٢٠٢٦-..."처럼 바뀌어 서버 LocalDate 파싱이 실패한다
        Locale.setDefault(Locale.forLanguageTag("ar-EG"))

        val request = preset().toSubscribeRequest(calendarOf(2026, 1, 5))

        assertEquals("2026-01-05", request.date)
    }

    // ---- 목록 표시 문구 ----

    @Test
    fun 원화_월간_프리셋은_카테고리_가격_주기를_표시한다() {
        assertEquals("OTT · 13,500원 / 월", preset().toInfoText())
    }

    @Test
    fun 달러_프리셋은_달러_기호를_앞에_붙인다() {
        assertEquals(
            "AI · $11.99 / 월",
            preset(price = 11.99, currency = "USD", subCategory = SubCategory.ETC, customCategoryTag = "AI").toInfoText()
        )
    }

    @Test
    fun 기타_카테고리는_세부_태그를_표시하고_태그가_없으면_기타로_표시한다() {
        assertEquals("클라우드 · 2,400원 / 월", preset(price = 2400.0, subCategory = SubCategory.ETC, customCategoryTag = "클라우드").toInfoText())
        assertEquals("기타 · 2,400원 / 월", preset(price = 2400.0, subCategory = SubCategory.ETC, customCategoryTag = null).toInfoText())
        assertEquals("기타 · 2,400원 / 월", preset(price = 2400.0, subCategory = SubCategory.ETC, customCategoryTag = "").toInfoText())
    }

    @Test
    fun 기타가_아닌_카테고리는_태그가_있어도_카테고리명을_표시한다() {
        assertEquals("음악 · 10,900원 / 월", preset(price = 10900.0, subCategory = SubCategory.MUSIC, customCategoryTag = "무시됨").toInfoText())
    }

    @Test
    fun 결제주기별_접미사를_붙인다() {
        assertEquals("게임 · 19,900원 / 년", preset(price = 19900.0, term = Term.YEAR, subCategory = SubCategory.GAME).toInfoText())
        assertEquals("생활 · 1,000원 / 주", preset(price = 1000.0, term = Term.WEEK, subCategory = SubCategory.LIFESTYLE).toInfoText())
    }

    @Test
    fun 기기_언어와_무관하게_천단위_구분은_쉼표를_쓴다() {
        Locale.setDefault(Locale.GERMANY)
        assertEquals("OTT · 13,500원 / 월", preset().toInfoText())
    }

    // ---- 서버 응답 파싱 ----

    @Test
    fun 서버_프리셋_응답_JSON을_모델로_파싱한다() {
        val json = """
            [
              {"code":"NETFLIX","name":"넷플릭스","price":13500.0,"currency":"KRW","term":"MONTH","subCategory":"OTT","customCategoryTag":null},
              {"code":"CLAUDE_PRO","name":"Claude Pro","price":20.0,"currency":"USD","term":"MONTH","subCategory":"ETC","customCategoryTag":"AI"},
              {"code":"NINTENDO_SWITCH_ONLINE","name":"닌텐도 스위치 온라인","price":19900.0,"currency":"KRW","term":"YEAR","subCategory":"GAME","customCategoryTag":null}
            ]
        """.trimIndent()

        val presets: List<SubscribePreset> =
            Gson().fromJson(json, object : TypeToken<List<SubscribePreset>>() {}.type)

        assertEquals(3, presets.size)
        assertEquals("NETFLIX", presets[0].code)
        assertEquals(SubCategory.OTT, presets[0].subCategory)
        assertNull(presets[0].customCategoryTag)
        assertEquals("USD", presets[1].currency)
        assertEquals("AI", presets[1].customCategoryTag)
        assertEquals(Term.YEAR, presets[2].term)
    }
}
