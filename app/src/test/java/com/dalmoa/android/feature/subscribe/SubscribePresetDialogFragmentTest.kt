package com.dalmoa.android.feature.subscribe

import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.fragment.app.testing.FragmentScenario
import androidx.fragment.app.testing.launchFragment
import androidx.lifecycle.Lifecycle
import androidx.recyclerview.widget.RecyclerView
import com.dalmoa.android.R
import com.dalmoa.android.data.remote.api.SubscribeApi
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.time.LocalDate
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 프리셋 팝업을 Robolectric으로 띄우고 MockWebServer로 서버 응답을 흉내 내어 검증한다.
 * - 목록 조회 / 초성 검색 / 프리셋 등록 / 새로 만들기
 * - 등록 요청 중에는 팝업이 닫히지 않고 중복 등록되지 않음
 * - 목록 조회 실패 시 재시도 안내 및 탭하여 재시도
 */
@RunWith(RobolectricTestRunner::class)
class SubscribePresetDialogFragmentTest {

    private val server = MockWebServer()
    private val originalApiProvider = SubscribePresetDialogFragment.apiProvider

    // 요청별 응답을 테스트마다 바꿔 끼울 수 있도록 함수로 둔다
    @Volatile private var presetsResponse: () -> MockResponse = { MockResponse().setBody(PRESETS_JSON) }
    @Volatile private var createResponse: () -> MockResponse = { MockResponse().setBody(CREATED_JSON) }

    private val presetRequests = CopyOnWriteArrayList<RecordedRequest>()
    private val createRequests = CopyOnWriteArrayList<RecordedRequest>()
    private val results = mutableListOf<String?>()

    @Before
    fun setUp() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.method == "GET" && request.path == "/api/subscribe/presets" -> {
                    presetRequests += request
                    presetsResponse()
                }
                request.method == "POST" && request.path == "/api/subscribe" -> {
                    createRequests += request
                    createResponse()
                }
                else -> MockResponse().setResponseCode(404)
            }
        }
        server.start()

        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SubscribeApi::class.java)
        SubscribePresetDialogFragment.apiProvider = { api }
    }

    @After
    fun tearDown() {
        SubscribePresetDialogFragment.apiProvider = originalApiProvider
        server.shutdown()
    }

    // ---------------- 목록 조회 / 검색 ----------------

    @Test
    fun 팝업을_열면_프리셋_목록을_불러와_표시한다() {
        val fragment = launch()

        waitUntil { fragment.recyclerView().adapter!!.itemCount == 3 }
        assertEquals(View.GONE, fragment.progressBar().visibility)
        assertEquals(View.GONE, fragment.emptyView().visibility)
        assertEquals(1, presetRequests.size)
    }

    @Test
    fun 초성으로_검색하면_일치하는_프리셋만_남는다() {
        val fragment = launchAndWaitLoaded()

        fragment.searchInput().setText("ㄴㅍ")
        idle()

        assertEquals(1, fragment.recyclerView().adapter!!.itemCount)
        assertEquals("넷플릭스", fragment.nameAt(0))
    }

    @Test
    fun 검색_결과가_없으면_안내_문구를_보여주고_탭해도_다시_불러오지_않는다() {
        val fragment = launchAndWaitLoaded()

        fragment.searchInput().setText("없는서비스")
        idle()

        assertEquals(0, fragment.recyclerView().adapter!!.itemCount)
        assertEquals(View.VISIBLE, fragment.emptyView().visibility)
        assertEquals("검색 결과가 없습니다.", fragment.emptyView().text.toString())

        fragment.emptyView().performClick()
        idle()
        assertEquals(1, presetRequests.size)
    }

    // ---------------- 목록 조회 실패 (수정 4) ----------------

    @Test
    fun 목록_조회가_서버_오류면_재시도_안내를_보여준다() {
        presetsResponse = { MockResponse().setResponseCode(500) }

        val fragment = launch()

        waitUntil { fragment.emptyView().visibility == View.VISIBLE }
        assertEquals("프리셋을 불러오지 못했습니다.\n탭하여 다시 시도", fragment.emptyView().text.toString())
        assertEquals(View.GONE, fragment.progressBar().visibility)
        assertEquals(0, fragment.recyclerView().adapter!!.itemCount)
        assertEquals("프리셋을 불러오지 못했습니다 500", ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun 목록_조회가_네트워크_오류여도_재시도_안내를_보여준다() {
        presetsResponse = { MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START) }

        val fragment = launch()

        waitUntil { fragment.emptyView().visibility == View.VISIBLE }
        assertEquals("프리셋을 불러오지 못했습니다.\n탭하여 다시 시도", fragment.emptyView().text.toString())
        assertTrue(ShadowToast.getTextOfLatestToast().startsWith("네트워크 오류"))
    }

    @Test
    fun 실패_안내를_탭하면_다시_불러오고_성공하면_목록을_보여준다() {
        presetsResponse = { MockResponse().setResponseCode(500) }
        val fragment = launch()
        waitUntil { fragment.emptyView().visibility == View.VISIBLE }

        presetsResponse = { MockResponse().setBody(PRESETS_JSON) }
        fragment.emptyView().performClick()

        waitUntil { fragment.recyclerView().adapter!!.itemCount == 3 }
        assertEquals(View.GONE, fragment.emptyView().visibility)
        assertEquals(2, presetRequests.size)
    }

    // ---------------- 프리셋 등록 ----------------

    @Test
    fun 프리셋을_누르면_오늘_날짜로_등록하고_결과를_알린_뒤_닫힌다() {
        val fragment = launchAndWaitLoaded()

        fragment.clickPresetAt(1) // Claude Pro

        waitUntil { results.isNotEmpty() }
        assertEquals(listOf(SubscribePresetDialogFragment.ACTION_ADDED), results)
        assertEquals("Claude Pro 구독이 추가되었습니다.", ShadowToast.getTextOfLatestToast())
        waitUntil { !fragment.isAdded }

        val body = JSONObject(createRequests.single().body.readUtf8())
        assertEquals("Claude Pro", body.getString("name"))
        assertEquals(20.0, body.getDouble("price"), 0.0)
        assertEquals("USD", body.getString("currency"))
        assertEquals("ETC", body.getString("subCategory"))
        assertEquals("AI", body.getString("customCategoryTag"))
        assertEquals("MONTH", body.getString("term"))
        assertEquals(LocalDate.now().toString(), body.getString("date"))
    }

    @Test
    fun 등록이_실패하면_서버_메시지를_보여주고_팝업은_그대로_다시_누를_수_있다() {
        createResponse = { MockResponse().setResponseCode(400).setBody("""{"message":"잘못된 요청입니다."}""") }
        val fragment = launchAndWaitLoaded()

        fragment.clickPresetAt(0)

        waitUntil { ShadowToast.getTextOfLatestToast() == "잘못된 요청입니다." }
        idle()
        assertTrue(results.isEmpty())
        assertTrue(fragment.isAdded)
        assertTrue(fragment.isCancelable)
        assertTrue(fragment.createNewButton().isEnabled)
        assertEquals(View.GONE, fragment.progressBar().visibility)

        // 실패 후에는 다시 눌러 재시도할 수 있어야 한다
        fragment.clickPresetAt(0)
        waitUntil { createRequests.size == 2 }
    }

    // ---------------- 등록 중 닫힘/중복 방지 (수정 1) ----------------

    @Test
    fun 등록_요청_중에는_팝업을_닫을_수_없고_입력이_잠긴다() {
        val release = CountDownLatch(1)
        createResponse = {
            release.await(5, TimeUnit.SECONDS)
            MockResponse().setBody(CREATED_JSON)
        }
        val fragment = launchAndWaitLoaded()

        fragment.clickPresetAt(0)
        waitUntil { createRequests.size == 1 }

        assertFalse(fragment.isCancelable)
        assertEquals(View.VISIBLE, fragment.progressBar().visibility)
        assertFalse(fragment.createNewButton().isEnabled)
        assertFalse(fragment.searchInput().isEnabled)

        // 뒤로 가기를 눌러도 닫히지 않는다
        fragment.requireDialog().onBackPressed()
        idle()
        assertTrue(fragment.requireDialog().isShowing)
        assertTrue(fragment.isAdded)

        // 응답이 오면 정상적으로 결과를 알리고 닫힌다 (홈 목록 갱신 보장)
        release.countDown()
        waitUntil { results.isNotEmpty() }
        assertEquals(listOf(SubscribePresetDialogFragment.ACTION_ADDED), results)
        waitUntil { !fragment.isAdded }
    }

    @Test
    fun 등록_요청_중에_프리셋을_여러_번_눌러도_한_번만_등록된다() {
        val release = CountDownLatch(1)
        createResponse = {
            release.await(5, TimeUnit.SECONDS)
            MockResponse().setBody(CREATED_JSON)
        }
        val fragment = launchAndWaitLoaded()

        fragment.clickPresetAt(0)
        fragment.clickPresetAt(0)
        fragment.clickPresetAt(2)
        waitUntil { createRequests.size >= 1 }

        release.countDown()
        waitUntil { results.isNotEmpty() }
        idle()

        assertEquals(1, createRequests.size)
        assertEquals(1, results.size)
    }

    // ---------------- 새로 만들기 ----------------

    @Test
    fun 새로_만들기를_누르면_직접_입력_결과를_알리고_닫힌다() {
        val fragment = launchAndWaitLoaded()

        fragment.createNewButton().performClick()
        idle()

        assertEquals(listOf(SubscribePresetDialogFragment.ACTION_CREATE_NEW), results)
        assertFalse(fragment.isAdded)
        assertTrue(createRequests.isEmpty())
    }

    // ---------------- helpers ----------------

    private lateinit var scenario: FragmentScenario<SubscribePresetDialogFragment>

    private fun launch(): SubscribePresetDialogFragment {
        scenario = launchFragment<SubscribePresetDialogFragment>(
            themeResId = R.style.Theme_DalmoaAndroid,
            initialState = Lifecycle.State.RESUMED
        )
        lateinit var fragment: SubscribePresetDialogFragment
        scenario.onFragment { f ->
            fragment = f
            f.parentFragmentManager.setFragmentResultListener(
                SubscribePresetDialogFragment.REQUEST_KEY, f.requireActivity()
            ) { _, bundle -> results += bundle.getString(SubscribePresetDialogFragment.KEY_ACTION) }
        }
        return fragment
    }

    private fun launchAndWaitLoaded(): SubscribePresetDialogFragment {
        val fragment = launch()
        waitUntil { fragment.recyclerView().adapter!!.itemCount == 3 }
        return fragment
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    // Retrofit 응답은 OkHttp 스레드에서 오므로, 메인 루퍼를 돌리면서 조건이 만족될 때까지 기다린다
    private fun waitUntil(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            idle()
            if (condition()) return
            Thread.sleep(10)
        }
        idle()
        if (!condition()) throw AssertionError("조건이 ${timeoutMs}ms 안에 만족되지 않았습니다.")
    }

    private fun SubscribePresetDialogFragment.view(id: Int): View = requireDialog().findViewById(id)
    private fun SubscribePresetDialogFragment.recyclerView() = view(R.id.rvPresets) as RecyclerView
    private fun SubscribePresetDialogFragment.progressBar() = view(R.id.progressBar) as ProgressBar
    private fun SubscribePresetDialogFragment.emptyView() = view(R.id.tvEmpty) as TextView
    private fun SubscribePresetDialogFragment.searchInput() = view(R.id.etSearch) as EditText
    private fun SubscribePresetDialogFragment.createNewButton() = view(R.id.btnCreateNew) as Button

    private fun SubscribePresetDialogFragment.layoutList(): RecyclerView {
        val rv = recyclerView()
        rv.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
        )
        rv.layout(0, 0, 1080, 1920)
        return rv
    }

    private fun SubscribePresetDialogFragment.nameAt(position: Int): String {
        val itemView = layoutList().findViewHolderForAdapterPosition(position)!!.itemView
        return itemView.findViewById<TextView>(R.id.tvPresetName).text.toString()
    }

    private fun SubscribePresetDialogFragment.clickPresetAt(position: Int) {
        layoutList().findViewHolderForAdapterPosition(position)!!.itemView.performClick()
    }

    private companion object {
        const val PRESETS_JSON = """
            [
              {"code":"NETFLIX","name":"넷플릭스","price":13500.0,"currency":"KRW","term":"MONTH","subCategory":"OTT","customCategoryTag":null},
              {"code":"CLAUDE_PRO","name":"Claude Pro","price":20.0,"currency":"USD","term":"MONTH","subCategory":"ETC","customCategoryTag":"AI"},
              {"code":"MELON","name":"멜론","price":10900.0,"currency":"KRW","term":"MONTH","subCategory":"MUSIC","customCategoryTag":null}
            ]
        """
        const val CREATED_JSON = """{"id":1,"name":"넷플릭스","price":13500.0,"currency":"KRW","term":"MONTH"}"""
    }
}
