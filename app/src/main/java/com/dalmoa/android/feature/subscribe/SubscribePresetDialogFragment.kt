package com.dalmoa.android.feature.subscribe

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.core.os.bundleOf
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.setFragmentResult
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.dalmoa.android.adapter.SubscribePresetAdapter
import com.dalmoa.android.core.ApiClient
import com.dalmoa.android.core.matchesHangulQuery
import com.dalmoa.android.data.remote.api.SubscribeApi
import com.dalmoa.android.data.remote.dto.ErrorResponse
import com.dalmoa.android.data.remote.dto.subscribe.SubscribeRequest
import com.dalmoa.android.databinding.DialogSubscribePresetBinding
import com.dalmoa.android.model.SubscribePreset
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

// 구독 추가 시 프리셋을 검색/선택해 바로 등록하거나, 직접 입력 화면으로 넘어가는 팝업
class SubscribePresetDialogFragment : DialogFragment() {

    private var _binding: DialogSubscribePresetBinding? = null
    private val binding get() = _binding!!
    private val adapter = SubscribePresetAdapter(emptyList()) { preset -> addPreset(preset) }
    private var allPresets: List<SubscribePreset> = emptyList()
    // 프리셋 연타로 같은 구독이 중복 등록되는 것을 막기 위한 플래그
    private var isAdding = false
    // 프리셋 목록 조회 실패 여부 (빈 화면 대신 재시도 안내를 보여주기 위함)
    private var loadFailed = false

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        _binding = DialogSubscribePresetBinding.inflate(LayoutInflater.from(requireContext()))

        binding.rvPresets.layoutManager = LinearLayoutManager(requireContext())
        binding.rvPresets.adapter = adapter

        binding.etSearch.doAfterTextChanged { applyFilter() }

        binding.tvEmpty.setOnClickListener {
            if (loadFailed) loadPresets()
        }

        binding.btnCreateNew.setOnClickListener {
            setFragmentResult(REQUEST_KEY, bundleOf(KEY_ACTION to ACTION_CREATE_NEW))
            dismiss()
        }

        loadPresets()

        return MaterialAlertDialogBuilder(requireContext())
            .setView(binding.root)
            .create()
    }

    private fun loadPresets() {
        loadFailed = false
        binding.tvEmpty.visibility = View.GONE
        binding.progressBar.visibility = View.VISIBLE
        lifecycleScope.launch {
            try {
                val response = apiProvider(requireContext()).getPresets()
                if (response.isSuccessful) {
                    allPresets = response.body() ?: emptyList()
                } else {
                    loadFailed = true
                    Toast.makeText(context, "프리셋을 불러오지 못했습니다 ${response.code()}", Toast.LENGTH_SHORT).show()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                loadFailed = true
                Toast.makeText(context, "네트워크 오류: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                _binding?.progressBar?.visibility = View.GONE
            }
            applyFilter()
        }
    }

    private fun applyFilter() {
        val binding = _binding ?: return
        if (loadFailed) {
            adapter.updateData(emptyList())
            binding.tvEmpty.text = "프리셋을 불러오지 못했습니다.\n탭하여 다시 시도"
            binding.tvEmpty.visibility = View.VISIBLE
            return
        }
        val query = binding.etSearch.text?.toString().orEmpty()
        val filtered = allPresets.filter { matchesHangulQuery(it.name, query) }
        adapter.updateData(filtered)
        binding.tvEmpty.text = "검색 결과가 없습니다."
        binding.tvEmpty.visibility = if (filtered.isEmpty() && allPresets.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private fun addPreset(preset: SubscribePreset) {
        if (isAdding) return
        setAdding(true)

        val request = preset.toSubscribeRequest(Calendar.getInstance())

        // 등록 완료 직후 팝업이 닫혀도 토스트를 띄울 수 있도록 앱 컨텍스트를 사용
        val appContext = requireContext().applicationContext
        lifecycleScope.launch {
            try {
                val response = apiProvider(appContext).createSubscribe(request)
                if (response.isSuccessful) {
                    Toast.makeText(appContext, "${preset.name} 구독이 추가되었습니다.", Toast.LENGTH_SHORT).show()
                    setFragmentResult(REQUEST_KEY, bundleOf(KEY_ACTION to ACTION_ADDED))
                    dismiss()
                } else {
                    val errorBody = response.errorBody()?.string()
                    val errorMessage = try {
                        Gson().fromJson(errorBody, ErrorResponse::class.java).message
                    } catch (e: Exception) {
                        "저장 실패: ${response.code()}"
                    }
                    Toast.makeText(appContext, errorMessage, Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(appContext, "네트워크 오류: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                setAdding(false)
            }
        }
    }

    // 등록 요청 중에는 팝업이 닫히지 않게 막는다.
    // 닫히면 lifecycleScope가 취소되어, 서버엔 저장됐는데 홈 목록이 갱신되지 않는 문제가 생김
    private fun setAdding(adding: Boolean) {
        isAdding = adding
        isCancelable = !adding
        val binding = _binding ?: return
        binding.progressBar.visibility = if (adding) View.VISIBLE else View.GONE
        binding.btnCreateNew.isEnabled = !adding
        binding.etSearch.isEnabled = !adding
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val REQUEST_KEY = "subscribePresetRequest"
        const val KEY_ACTION = "action"
        const val ACTION_ADDED = "added"
        const val ACTION_CREATE_NEW = "createNew"

        // 테스트에서 MockWebServer를 바라보는 API로 교체하기 위한 주입 지점
        @VisibleForTesting
        internal var apiProvider: (Context) -> SubscribeApi = { context ->
            ApiClient.init(context)
            ApiClient.retrofit.create(SubscribeApi::class.java)
        }
    }
}

// 프리셋은 오늘을 구독 시작일이자 결제 기준일로 등록 (다르면 상세 화면에서 수정)
// 날짜는 서버가 LocalDate로 파싱하므로 기기 언어와 무관하게 ASCII 숫자(yyyy-MM-dd)로 만든다
internal fun SubscribePreset.toSubscribeRequest(today: Calendar): SubscribeRequest {
    val date = String.format(
        Locale.US,
        "%04d-%02d-%02d",
        today.get(Calendar.YEAR),
        today.get(Calendar.MONTH) + 1,
        today.get(Calendar.DAY_OF_MONTH)
    )
    return SubscribeRequest(
        name = name,
        price = price,
        currency = currency,
        date = date,
        subCategory = subCategory,
        customCategoryTag = customCategoryTag,
        term = term
    )
}
