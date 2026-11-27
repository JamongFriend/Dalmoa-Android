package com.dalmoa.android.feature.subscribe

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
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
import kotlinx.coroutines.launch
import java.util.Calendar

// 구독 추가 시 프리셋을 검색/선택해 바로 등록하거나, 직접 입력 화면으로 넘어가는 팝업
class SubscribePresetDialogFragment : DialogFragment() {

    private var _binding: DialogSubscribePresetBinding? = null
    private val binding get() = _binding!!
    private val adapter = SubscribePresetAdapter(emptyList()) { preset -> addPreset(preset) }
    private var allPresets: List<SubscribePreset> = emptyList()
    // 프리셋 연타로 같은 구독이 중복 등록되는 것을 막기 위한 플래그
    private var isAdding = false

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        ApiClient.init(requireContext())
        _binding = DialogSubscribePresetBinding.inflate(LayoutInflater.from(requireContext()))

        binding.rvPresets.layoutManager = LinearLayoutManager(requireContext())
        binding.rvPresets.adapter = adapter

        binding.etSearch.doAfterTextChanged { applyFilter() }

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
        binding.progressBar.visibility = View.VISIBLE
        lifecycleScope.launch {
            try {
                val response = ApiClient.retrofit.create(SubscribeApi::class.java).getPresets()
                if (response.isSuccessful) {
                    allPresets = response.body() ?: emptyList()
                    applyFilter()
                } else {
                    Toast.makeText(context, "프리셋을 불러오지 못했습니다 ${response.code()}", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "네트워크 오류: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                _binding?.progressBar?.visibility = View.GONE
            }
        }
    }

    private fun applyFilter() {
        val binding = _binding ?: return
        val query = binding.etSearch.text?.toString().orEmpty()
        val filtered = allPresets.filter { matchesHangulQuery(it.name, query) }
        adapter.updateData(filtered)
        binding.tvEmpty.visibility = if (filtered.isEmpty() && allPresets.isNotEmpty()) View.VISIBLE else View.GONE
    }

    private fun addPreset(preset: SubscribePreset) {
        if (isAdding) return
        isAdding = true

        // 프리셋은 오늘을 구독 시작일이자 결제 기준일로 등록 (다르면 상세 화면에서 수정)
        val today = Calendar.getInstance()
        val date = "%04d-%02d-%02d".format(
            today.get(Calendar.YEAR),
            today.get(Calendar.MONTH) + 1,
            today.get(Calendar.DAY_OF_MONTH)
        )

        val request = SubscribeRequest(
            name = preset.name,
            price = preset.price,
            currency = preset.currency,
            date = date,
            subCategory = preset.subCategory,
            customCategoryTag = preset.customCategoryTag,
            term = preset.term
        )

        // 등록 완료 직후 팝업이 닫혀도 토스트를 띄울 수 있도록 앱 컨텍스트를 사용
        val appContext = requireContext().applicationContext
        lifecycleScope.launch {
            try {
                val response = ApiClient.retrofit.create(SubscribeApi::class.java).createSubscribe(request)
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
                isAdding = false
            }
        }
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
    }
}
